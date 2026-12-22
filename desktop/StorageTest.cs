// Offline WebP and file-system checks, no calls to Pinterest.
using System;
using System.IO;
using System.Net.Http;
using System.Threading;
using System.Threading.Tasks;
using System.Linq;

class StorageTest : HttpMessageHandler {
    byte[] bytes=Convert.FromBase64String("UklGRjwAAABXRUJQVlA4IDAAAADQAQCdASoCAAIAAUAmJaACdLoB+AADsAD+8ut//NgVzXPv9//S4P0uD9Lg/9KQAAA=");
    int requests;
    protected override Task<HttpResponseMessage> SendAsync(HttpRequestMessage req,CancellationToken ct){
        requests++;
        return Task.FromResult(new HttpResponseMessage{Content=new ByteArrayContent(bytes)});
    }
    static void Check(bool ok){if(!ok)throw new Exception("assertion failed");}
    static async Task Main(){
        string root=Path.Combine(Path.GetTempPath(),Guid.NewGuid().ToString());
        var handler=new StorageTest();
        using(var http=new HttpClient(handler)){
            Task<string> Save(string pin)=>Storage.Save(root,"CON","测试",pin,"https://i.pinimg.com/example.webp",CancellationToken.None,http);
            try{
                var dir=Path.Combine(root,"_CON","测试");
                Directory.CreateDirectory(dir);
                var conflict=Path.Combine(dir,"1.webp");
                var output=Path.Combine(dir,"1-1.webp");
                File.WriteAllText(conflict,"keep");
                Check(await Save("1")=="已保存");
                Check(File.ReadAllText(conflict)=="keep"&&File.ReadAllBytes(output).SequenceEqual(handler.bytes));
                Check(await Save("1")=="跳过"&&handler.requests==1);
                Check(await Save("2")=="跳过"&&handler.requests==2);
                File.Delete(output);
                Check(await Save("1")=="已保存"&&handler.requests==3);
                handler.bytes=handler.bytes.Take(25).ToArray();
                try{await Save("3");throw new Exception("truncation not detected");}
                catch(InvalidDataException){}
                Check(!File.Exists(Path.Combine(dir,"3.webp")));
                Console.WriteLine("PASS bytes, names, conflicts, incremental, duplicates, deleted target, truncation");
            } finally {Directory.Delete(root,true);}
        }
    }
}
