using System;
using System.IO;
using System.IO.Compression;
using System.Reflection;
using System.Threading.Tasks;
using System.Windows.Forms;
using System.Web.Script.Serialization;
using System.Collections.Generic;

internal static class Package {
    public const string Version="2.2.1";
    public static readonly string Home=Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData),"BossJobAssistant");
    public static string Assets=Path.Combine(Home,"app",Version);
    public static string Data=Path.Combine(Home,"data");
    public static void Extract(string target) {
        string destination=Path.GetFullPath(target);
        if(File.Exists(Path.Combine(destination,"ready.txt")))return;
        string staging=destination+".preparing-"+Guid.NewGuid().ToString("N");
        Directory.CreateDirectory(staging);
        using(Stream payload=Assembly.GetExecutingAssembly().GetManifestResourceStream("BossPayload.zip")) {
            if(payload==null)throw new InvalidOperationException("缺少运行包，请使用Release提供的完整EXE。");
            using(var archive=new ZipArchive(payload,ZipArchiveMode.Read)) {
                foreach(var entry in archive.Entries) {
                    string path=Path.GetFullPath(Path.Combine(staging,entry.FullName));
                    if(!path.StartsWith(staging+Path.DirectorySeparatorChar,StringComparison.OrdinalIgnoreCase)||entry.FullName.Contains(":"))throw new InvalidDataException("运行包路径无效");
                    if(entry.FullName.EndsWith("/")){Directory.CreateDirectory(path);continue;}
                    Directory.CreateDirectory(Path.GetDirectoryName(path));
                    using(var input=entry.Open())using(var output=File.Create(path))input.CopyTo(output);
                }
            }
        }
        if(!File.Exists(Path.Combine(staging,"app.jar"))||!File.Exists(Path.Combine(staging,"runtime","bin","java.exe"))||!File.Exists(Path.Combine(staging,"node","node.exe")))throw new InvalidDataException("运行包不完整");
        File.WriteAllText(Path.Combine(staging,"ready.txt"),Version);
        Directory.CreateDirectory(Path.GetDirectoryName(destination));Directory.Move(staging,destination);
    }
    public static int ReadLimit() {
        string path=Path.Combine(Data,"settings.json");
        if(!File.Exists(path))return 120;
        var value=new JavaScriptSerializer().Deserialize<Dictionary<string,int>>(File.ReadAllText(path));
        int limit=value["dailyLimit"];Validate(limit);return limit;
    }
    public static void Validate(int limit) {if(limit<1||limit>10000)throw new ArgumentException("每日上限需为1到10000的整数");}
    public static void SaveLimit(int limit) {
        Validate(limit);Directory.CreateDirectory(Data);
        File.WriteAllText(Path.Combine(Data,"settings.json"),new JavaScriptSerializer().Serialize(new Dictionary<string,int>{{"dailyLimit",limit}}));
    }
}

internal sealed class PrepareWindow : Form {
    public bool Success;
    public PrepareWindow() {
        Text="BOSS 求职助手";Width=430;Height=150;StartPosition=FormStartPosition.CenterScreen;MaximizeBox=false;MinimizeBox=false;
        var label=new Label{Text="首次准备运行环境，请稍候…",Left=25,Top=25,Width=370};Controls.Add(label);
        Controls.Add(new ProgressBar{Left=25,Top=65,Width=370,Style=ProgressBarStyle.Marquee});
        Shown+=async(s,e)=>{try{await Task.Run(()=>Package.Extract(Package.Assets));Success=true;}catch(Exception error){MessageBox.Show(this,"准备失败："+error.Message);}Close();};
    }
}
