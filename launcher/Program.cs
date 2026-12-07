using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Net;
using System.Threading;
using System.Threading.Tasks;
using System.Web.Script.Serialization;
using System.Windows.Forms;

internal static class Program {
    [STAThread] private static int Main(string[] args) {
        if(args.Length==2 && args[0]=="--extract-only") {try{Package.Extract(args[1]);return 0;}catch{return 1;}}
        if(args.Length==2 && args[0]=="--test-settings") {
            try{Package.Data=args[1];Package.SaveLimit(37);if(Package.ReadLimit()!=37)return 2;return 0;}catch{return 1;}
        }
        bool created;
        using(var mutex=new Mutex(true,"Local\\BossJobAssistantLauncher",out created)) {
            if(!created) {MessageBox.Show("启动器已经打开，请使用现有窗口。","BOSS求职助手");return 0;}
            Application.EnableVisualStyles();Application.SetCompatibleTextRenderingDefault(false);
            if(!File.Exists(Path.Combine(Package.Assets,"ready.txt"))) {
                using(var preparation=new PrepareWindow()){Application.Run(preparation);if(!preparation.Success)return 1;}
            }
            Application.Run(new Launcher());mutex.ReleaseMutex();return 0;
        }
    }
}

internal sealed class Launcher : Form {
    private readonly string root=Package.Data;
    private const string Api="http://127.0.0.1:9527";
    private readonly Label status=new Label(),detail=new Label();
    private readonly Button start=new Button(),open=new Button(),stop=new Button();
    private readonly System.Windows.Forms.Timer timer=new System.Windows.Forms.Timer();
    private Process launched,observed;
    private readonly NumericUpDown limit=new NumericUpDown();
    private readonly Button saveLimit=new Button();
    private bool changingLimit;
    private Dictionary<string,object> online;
    private bool polling,wantStop,wantClose,shutdownSent,canClose;
    private DateTime startedAt=DateTime.Now;

    public Launcher() {
        Text="BOSS求职助手 v"+Package.Version;ClientSize=new Size(540,410);StartPosition=FormStartPosition.CenterScreen;
        FormBorderStyle=FormBorderStyle.FixedDialog;MaximizeBox=false;BackColor=Color.White;
        Font=new Font("Microsoft YaHei UI",10);
        var title=LabelAt("BOSS 岗位搜索与投递",24,24,490,40);title.Font=new Font(Font.FontFamily,16,FontStyle.Bold);
        Place(status,24,85,490,28);status.Text="正在读取程序状态…";status.AccessibleName="程序状态";
        Place(detail,24,120,490,55);detail.ForeColor=Color.DimGray;
        ButtonAt(start,"开启程序",24);ButtonAt(open,"打开工作台",195);ButtonAt(stop,"关闭程序",366);
        start.BackColor=Color.FromArgb(15,118,110);start.ForeColor=Color.White;
        limit.Minimum=1;limit.Maximum=10000;limit.Value=Package.ReadLimit();Place(limit,150,190,110,30);
        LabelAt("本地每日上限",24,193,125,28);saveLimit.Text="保存上限";Place(saveLimit,285,188,120,34);
        saveLimit.Click+=(s,e)=>SaveLimit();limit.ValueChanged+=(s,e)=>changingLimit=true;
        var hint=LabelAt("开启后检查登录、确认条件并选择任务。\n关闭程序会先停止任务、保存登录和岗位记录。\n本地上限不改变平台限制；运行中修改须先停止任务。",24,310,490,85);hint.ForeColor=Color.DimGray;
        start.Click+=(s,e)=>StartService();open.Click+=(s,e)=>Process.Start(Api+"/boss/");stop.Click+=(s,e)=>{wantStop=true;RefreshStatus();};
        timer.Interval=1500;timer.Tick+=(s,e)=>RefreshStatus();
        Shown+=(s,e)=>{RefreshStatus();timer.Start();};
        FormClosing+=(s,e)=>{
            if(canClose) return;
            e.Cancel=true;wantClose=true;wantStop=true;RefreshStatus();
        };
    }
    private void Place(Control control,int x,int y,int width,int height) {control.Location=new Point(x,y);control.Size=new Size(width,height);Controls.Add(control);}
    private Label LabelAt(string text,int x,int y,int width,int height) {var label=new Label();label.Text=text;Place(label,x,y,width,height);return label;}
    private void ButtonAt(Button button,string text,int x) {button.Text=text;button.FlatStyle=FlatStyle.Flat;Place(button,x,245,150,42);}
    private string Runtime(string name) {return Path.Combine(root,".local-runtime",name);}
    private static bool Alive(Process process) {try {if(process==null)return false;process.Refresh();return !process.HasExited;}catch{return false;}}
    private bool TrackedAlive() {return Alive(launched)||Alive(observed);}
    private Dictionary<string,object> ReadStatus() {
        try {
            var request=(HttpWebRequest)WebRequest.Create(Api+"/api/app/status");request.Timeout=900;request.ReadWriteTimeout=900;request.Proxy=null;
            using(var response=request.GetResponse())using(var reader=new StreamReader(response.GetResponseStream())) {
                var value=new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(reader.ReadToEnd());
                if(value.ContainsKey("application")&&(string)value["application"]=="boss-workbench"&&value.ContainsKey("installationId")&&(string)value["installationId"]==InstallId()) return value;
            }
        } catch { }
        return null;
    }
    private void SendShutdown() {
        var token=File.ReadAllText(Runtime("launcher-token")).Trim();
        var request=(HttpWebRequest)WebRequest.Create(Api+"/api/app/shutdown");request.Method="POST";request.ContentLength=0;
        request.Headers.Add("X-Launcher-Token",token);request.Timeout=3000;request.ReadWriteTimeout=3000;request.Proxy=null;
        using(var response=request.GetResponse()) { }
    }
    private async void RefreshStatus() {
        if(polling||IsDisposed) return;
        polling=true;
        try {
            online=await Task.Run(()=>ReadStatus());
            if(IsDisposed)return;
            if(online!=null) {
                int processId=Convert.ToInt32(online["pid"]);
                if(observed==null||observed.Id!=processId) {if(observed!=null)observed.Dispose();observed=Process.GetProcessById(processId);}
                bool stopping=(string)online["state"]=="STOPPING";
                status.Text=stopping?"正在关闭程序…":"程序在线  |  PID "+processId;status.ForeColor=Color.FromArgb(15,118,110);
                detail.Text=(string)online["message"];start.Enabled=false;
                var settings=await Task.Run(()=>ReadSettings());
                if(settings!=null){saveLimit.Enabled=!Convert.ToBoolean(settings["taskRunning"]);if(!changingLimit)limit.Value=Convert.ToInt32(settings["dailyLimit"]);}open.Enabled=!wantStop&&!stopping;stop.Enabled=!wantStop&&!stopping;
                if(wantStop&&!shutdownSent) {await Task.Run(()=>SendShutdown());shutdownSent=true;}
            } else if(TrackedAlive()) {
                status.Text=wantStop?"正在等待进程退出…":"正在开启程序…";
                detail.Text=shutdownSent?"浏览器和数据库正在正常关闭。":"首次启动可能需要几秒，请等待。";
                if((DateTime.Now-startedAt).TotalSeconds>60&&!shutdownSent)detail.Text="启动尚未完成，请查看 .local-runtime\\launcher.stderr.log。";
                start.Enabled=false;open.Enabled=false;stop.Enabled=false;
            } else {
                status.Text="程序已关闭";status.ForeColor=Color.DimGray;detail.Text="没有运行中的求职任务。登录资料与岗位记录保留在本机。";
                start.Enabled=true;open.Enabled=false;stop.Enabled=false;wantStop=false;shutdownSent=false;
                if(wantClose) {canClose=true;Close();}
            }
        } catch(Exception e) {detail.Text="操作未完成："+e.Message;wantStop=false;wantClose=false;}
        finally {if(!IsDisposed)status.AccessibleName=status.Text;polling=false;}
    }
    private void StartService() {
        try {
            if(online!=null||TrackedAlive()||wantClose)return;
            string java=Path.Combine(Package.Assets,"runtime","bin","java.exe");
            string jar=Path.Combine(Package.Assets,"app.jar");
            if(jar==null||!File.Exists(java))throw new InvalidOperationException("缺少已构建程序或Java，请先完成本机构建。");
            Directory.CreateDirectory(Runtime(""));Package.SaveLimit((int)limit.Value);
            var info=new ProcessStartInfo(java,"-Dplaywright.cli.dir=\""+Path.Combine(Package.Assets,"patchright-driver")+"\" -jar \""+jar+"\" --server.address=127.0.0.1 --server.port=9527 --boss.daily-limit="+(int)limit.Value+" --boss.install-id="+InstallId());
            info.WorkingDirectory=root;info.UseShellExecute=false;info.CreateNoWindow=true;
            info.RedirectStandardOutput=true;info.RedirectStandardError=true;
            info.StandardOutputEncoding=System.Text.Encoding.UTF8;info.StandardErrorEncoding=System.Text.Encoding.UTF8;
            info.EnvironmentVariables["PLAYWRIGHT_NODEJS_PATH"]=Path.Combine(Package.Assets,"node","node.exe");
            var process=new Process();process.StartInfo=info;
            process.OutputDataReceived+=(s,e)=>AppendLog("launcher.stdout.log",e.Data);process.ErrorDataReceived+=(s,e)=>AppendLog("launcher.stderr.log",e.Data);
            process.Start();process.BeginOutputReadLine();process.BeginErrorReadLine();
            launched=process;startedAt=DateTime.Now;wantStop=false;shutdownSent=false;start.Enabled=false;
            RefreshStatus();
        } catch(Exception e) {MessageBox.Show(this,e.Message,"无法开启程序");}
    }
    private static string InstallId() {
        using(var sha=System.Security.Cryptography.SHA256.Create())return BitConverter.ToString(sha.ComputeHash(System.Text.Encoding.UTF8.GetBytes(Package.Data.ToLowerInvariant()))).Replace("-","").ToLowerInvariant();
    }
    private Dictionary<string,object> ReadSettings() {
        try{var request=(HttpWebRequest)WebRequest.Create(Api+"/api/app/settings");request.Timeout=1200;request.Proxy=null;
            using(var response=request.GetResponse())using(var reader=new StreamReader(response.GetResponseStream()))return new JavaScriptSerializer().Deserialize<Dictionary<string,object>>(reader.ReadToEnd());
        }catch{return null;}
    }
    private async void SaveLimit() {
        int number=(int)limit.Value;saveLimit.Enabled=false;
        try {
            if(online!=null) await Task.Run(()=>{
                var request=(HttpWebRequest)WebRequest.Create(Api+"/api/app/settings");request.Method="PUT";request.Proxy=null;request.Timeout=3000;
                request.Headers.Add("X-Launcher-Token",File.ReadAllText(Runtime("launcher-token")).Trim());request.ContentType="application/json";
                byte[] body=System.Text.Encoding.UTF8.GetBytes("{\"dailyLimit\":"+number+"}");request.ContentLength=body.Length;
                using(var output=request.GetRequestStream())output.Write(body,0,body.Length);
                using(var response=request.GetResponse()){}
            });
            Package.SaveLimit(number);changingLimit=false;detail.Text="上限已保存；已使用次数和防重记录保持不变。";
        }catch(Exception error){MessageBox.Show(this,"保存失败，请先停止任务："+error.Message);}
        finally{saveLimit.Enabled=true;}
    }
    private readonly object logLock=new object();
    private void AppendLog(string file,string text) {if(text==null)return;try{lock(logLock)File.AppendAllText(Runtime(file),text+Environment.NewLine);}catch{}}
    protected override void Dispose(bool disposing) {if(disposing){timer.Stop();timer.Dispose();if(launched!=null)launched.Dispose();if(observed!=null)observed.Dispose();}base.Dispose(disposing);}
}
