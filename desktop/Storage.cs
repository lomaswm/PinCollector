using System;
using System.IO;
using System.Text.RegularExpressions;
using System.Net.Http;
using System.Threading;
using System.Threading.Tasks;
using System.Security.Cryptography;
using System.Drawing;

static class Storage {
    static readonly HttpClient client=new HttpClient(new HttpClientHandler {AllowAutoRedirect=false,UseCookies=false}) {Timeout=TimeSpan.FromSeconds(65)};
    static string Name(string name) {
        string s=Regex.Replace(name??"", @"[<>:""/\\|?*\p{C}]", "_").Trim().TrimEnd('.');
        if(s.Length>54&&char.IsHighSurrogate(s[53]))s=s.Substring(0,53);
        if(s.Length>54)s=s.Substring(0,54).TrimEnd(' ','.');
        if(s.Length==0)return "个人收藏";
        return Regex.IsMatch(s,@"^(con|prn|aux|nul|com[0-9¹²³]|lpt[0-9¹²³]) *(\.|$)",RegexOptions.IgnoreCase)?"_"+s:s;
    }
    static string Format(byte[] b) {
        int n=b.Length;
        if(n<12)throw new InvalidDataException("图片过短");
        string head=System.Text.Encoding.ASCII.GetString(b,0,12);
        if(head.StartsWith("RIFF")&&head.EndsWith("WEBP")&&BitConverter.ToUInt32(b,4)==n-8)return ".webp";
        string ext;
        if(b[0]==255&&b[1]==216&&b[n-2]==255&&b[n-1]==217)ext=".jpg";
        else if(b[0]==137&&head.Substring(1,3)=="PNG"&&BitConverter.ToUInt32(b,n-4)==0x826042ae)ext=".png";
        else if(head.StartsWith("GIF8")&&b[n-1]==59)ext=".gif";
        else throw new InvalidDataException("图片不完整或格式暂不支持");
        using(var ms=new MemoryStream(b))
        using(var img=Image.FromStream(ms,false,true)) {
            if(img.Width<1||img.Height<1)throw new InvalidDataException("图片解码失败");
        }
        return ext;
    }
    static string Hash(Stream stream) {
        using(var sha=SHA256.Create())return BitConverter.ToString(sha.ComputeHash(stream)).Replace("-","");
    }
    static string HashFile(string path) {using(var f=File.OpenRead(path))return Hash(f);}
    public static async Task<string> Save(string root,string board,string section,string pin,string url,CancellationToken cancel,HttpClient source=null) {
        if(!Regex.IsMatch(pin,@"\A[0-9]{1,32}\z")||!url.StartsWith("https://i.pinimg.com/",StringComparison.Ordinal))throw new Exception("无效的图片链接");
        var dir=Path.Combine(root,Name(board));
        if(!String.IsNullOrWhiteSpace(section))dir=Path.Combine(dir,Name(section));
        Directory.CreateDirectory(dir);
        var meta=Path.Combine(dir,".pincollector");
        Directory.CreateDirectory(meta);
        File.SetAttributes(meta,File.GetAttributes(meta)|FileAttributes.Hidden);
        var record=Path.Combine(meta,pin+".txt");
        if(File.Exists(record)) {
            var a=File.ReadAllLines(record);
            if(a.Length==2&&Regex.IsMatch(a[0],@"^[0-9]+(-[0-9]+)?\.(jpg|png|webp|gif)$")) {
                var old=Path.Combine(dir,a[0]);
                if(File.Exists(old)&&HashFile(old)==a[1])return "跳过";
            }
        }
        byte[] bytes;
        using(var limit=CancellationTokenSource.CreateLinkedTokenSource(cancel)) {
            limit.CancelAfter(TimeSpan.FromSeconds(90));
            using(var r=await (source??client).GetAsync(url,HttpCompletionOption.ResponseHeadersRead,limit.Token)) {
                r.EnsureSuccessStatusCode();
                if((int)r.StatusCode!=200)throw new Exception("图片响应不完整");
                using(var s=await r.Content.ReadAsStreamAsync())
                using(var m=new MemoryStream())
                using(limit.Token.Register(()=>s.Dispose())) {
                    byte[] buf=new byte[65536]; int count;
                    while((count=await s.ReadAsync(buf,0,buf.Length,limit.Token))>0) {
                        if(m.Length+count>67108864)throw new Exception("文件超过 64 MiB");
                        m.Write(buf,0,count);
                    }
                    if(r.Content.Headers.ContentLength is long len&&m.Length!=len)throw new Exception("长度不符");
                    bytes=m.ToArray();
                }
            }
        }
        var ext=Format(bytes);
        var hash=Hash(new MemoryStream(bytes));
        var index=Path.Combine(meta,hash+".ref");
        string file=File.Exists(index)?File.ReadAllText(index):"";
        bool duplicate=Regex.IsMatch(file,@"^[0-9]+(-[0-9]+)?\.(jpg|png|webp|gif)$")&&File.Exists(Path.Combine(dir,file))&&HashFile(Path.Combine(dir,file))==hash;
        cancel.ThrowIfCancellationRequested();
        if(!duplicate) {
            int i=0;
            file=pin+ext;
            while(File.Exists(Path.Combine(dir,file))) {
                if(HashFile(Path.Combine(dir,file))==hash){duplicate=true;break;}
                file=pin+"-"+(++i)+ext;
            }
            if(!duplicate) {
                var temp=Path.Combine(meta,Guid.NewGuid()+".part");
                try {
                    File.WriteAllBytes(temp,bytes);
                    cancel.ThrowIfCancellationRequested();
                    File.Move(temp,Path.Combine(dir,file));
                } finally {File.Delete(temp);}
            }
            File.WriteAllText(index,file);
        }
        File.WriteAllLines(record,new[]{file,hash});
        return duplicate?"跳过":"已保存";
    }
}
