using System;
using System.IO;
using System.Drawing;
using System.Diagnostics;
using System.Windows.Forms;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

class Collector : Form {
    const string home = "https://www.pinterest.com/";
    const string panel = "https://collector.invalid/index.html";
    readonly string data = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"PinCollector");
    readonly WebView2 ui = new WebView2(), site = new WebView2();
    readonly JavaScriptSerializer json = new JavaScriptSerializer { MaxJsonLength=16777216 };
    string folder, reader;
    CancellationTokenSource active;
    bool wide;
    class Call {
        public int id {get;set;}
        public string op {get;set;}
        public string path {get;set;}
        public string board {get;set;}
        public string section {get;set;}
        public string pin {get;set;}
        public string url {get;set;}
    }
    [STAThread] static void Main() {
        using (var mutex = new Mutex(true,@"Local\PinCollector.Desktop",out bool first)) {
            if (!first) { MessageBox.Show("Pin Collector 已在运行。"); return; }
            Application.EnableVisualStyles();
            Application.Run(new Collector());
        }
    }
    Collector() {
        Text="Pin Collector   /   Windows  0.2.0 Alpha";
        StartPosition=FormStartPosition.CenterScreen;
        Size=new Size(1280,850); MinimumSize=new Size(840,540);
        Controls.AddRange(new Control[]{site,ui});
        Resize+=(s,e)=>LayoutViews();
        FormClosing+=(s,e)=>active?.Cancel();
        Shown+=Start;
    }
    void LayoutViews() {
        int left=wide?ClientSize.Width:Math.Min(ClientSize.Width/2, (int)(414*DeviceDpi/96f));
        site.Visible=!wide;
        if(!wide)site.SetBounds(left,0,ClientSize.Width-left,ClientSize.Height);
        ui.SetBounds(0,0,left,ClientSize.Height);
    }
    async void Start(object sender,EventArgs e) {
        try {
            Directory.CreateDirectory(data);
            var setting=Path.Combine(data,"directory.txt");
            folder=File.Exists(setting)?File.ReadAllText(setting):Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.MyPictures),"Pinterest");
            reader=File.ReadAllText(Path.Combine(Application.StartupPath,"read.js"));
            LayoutViews();
            var env=await CoreWebView2Environment.CreateAsync(null,Path.Combine(data,"Web"));
            await site.EnsureCoreWebView2Async(env);
            await ui.EnsureCoreWebView2Async(env);
            foreach(var v in new[]{site.CoreWebView2,ui.CoreWebView2}) {
                v.Settings.AreHostObjectsAllowed=false;
                v.Settings.AreDevToolsEnabled=false;
                v.Settings.IsPasswordAutosaveEnabled=false;
                v.Settings.IsGeneralAutofillEnabled=false;
                v.NewWindowRequested+=(s,a)=>a.Handled=true;
                v.DownloadStarting+=(s,a)=>a.Cancel=true;
                v.PermissionRequested+=(s,a)=>a.State=CoreWebView2PermissionState.Deny;
            }
            var web=site.CoreWebView2;
            web.Settings.IsWebMessageEnabled=false;
            web.NavigationStarting+=(s,a)=>a.Cancel=!a.Uri.StartsWith(home,StringComparison.Ordinal);
            web.Navigate(home);
            var app=ui.CoreWebView2;
            app.Settings.AreDefaultContextMenusEnabled=false;
            app.Settings.AreBrowserAcceleratorKeysEnabled=false;
            app.SetVirtualHostNameToFolderMapping("collector.invalid",Path.Combine(Application.StartupPath,"ui"),CoreWebView2HostResourceAccessKind.Deny);
            app.NavigationStarting+=(s,a)=>a.Cancel=a.Uri!=panel;
            app.WebMessageReceived+=Receive;
            app.Navigate(panel);
        } catch(Exception ex) {
            MessageBox.Show("启动失败，请检查解压目录和 Microsoft Edge WebView2 运行时。\n"+ex.Message);
            Close();
        }
    }
    async void Receive(object sender,CoreWebView2WebMessageReceivedEventArgs e) {
        if(e.Source!=panel || ui.CoreWebView2.Source!=panel)return;
        int id=0;
        object result=null;
        string error=null;
        try {
            var req=json.Deserialize<Call>(e.WebMessageAsJson);
            id=req.id;
            var web=site.CoreWebView2;
            switch(req.op) {
                case "folder": result=folder; break;
                case "choose":
                    await Task.Yield(); // Leave the WebView2 callback before entering a modal message loop.
                    if(active!=null)throw new Exception("下载中");
                    using(var dlg=new FolderBrowserDialog {Description="选择图片保存根目录",SelectedPath=folder}) {
                        if(dlg.ShowDialog(this)==DialogResult.OK) {
                            File.WriteAllText(Path.Combine(data,"directory.txt"),dlg.SelectedPath);
                            folder=dlg.SelectedPath;
                        }
                    }
                    result=folder; break;
                case "open":
                    Directory.CreateDirectory(folder);
                    Process.Start("explorer.exe","\""+folder+"\"");break;
                case "layout": wide=req.path=="wide";LayoutViews();break;
                case "back": if(web.CanGoBack)web.GoBack();break;
                case "reload": web.Reload();break;
                case "go":
                    if(!req.path.StartsWith("/")||req.path.Contains("\\")||req.path.StartsWith("//"))throw new Exception("无效链接");
                    web.Navigate(home+req.path.Substring(1));break;
                case "read":
                    if(!web.Source.StartsWith(home,StringComparison.Ordinal))throw new Exception("请打开 Pinterest");
                    result=json.DeserializeObject(await web.ExecuteScriptAsync(reader));break;
                case "cancel":active?.Cancel();break;
                case "save":
                    if(active!=null)throw new Exception("已有任务正在运行");
                    active=new CancellationTokenSource();
                    var token=active.Token;
                    var dest=folder;
                    try { result=await Task.Run(()=>Storage.Save(dest,req.board,req.section,req.pin,req.url,token)); }
                    finally {active.Dispose();active=null;}
                    break;
                default: throw new Exception("未知操作");
            }
        } catch(Exception ex) {error=ex.Message;}
        if(!IsDisposed&&!Disposing)ui.CoreWebView2.PostWebMessageAsJson(json.Serialize(new{id,result,error}));
    }
}
