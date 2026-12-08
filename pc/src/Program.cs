// ClaNotiNow: Claude Code 가 일을 마치면 폰으로 알림
//   ClaNotiNow.exe            설정 창 (페어링 QR · 후크 설치 · 알림 규칙 · 테스트)
//   ClaNotiNow.exe hook       Claude Code 후크 (stdin 으로 이벤트 JSON) → 필요하면 폰으로 보냄. 늘 0 으로 끝남
//   ClaNotiNow.exe test       테스트 알림 한 건 보내기
//   ClaNotiNow.exe decode <메시지>   (개발용) 암호문을 풀어 JSON 으로 출력
using System.Reflection;
using System.Text;
using ClaNotiNow.Core;

namespace ClaNotiNow;

public static class Program
{
    public static string Version => Assembly.GetExecutingAssembly().GetName().Version is { } v ? $"{v.Major}.{v.Minor}.{v.Build}" : "1.0.0";
    public const string Marker = "ClaNotiNow";

    /// <summary>후크가 가리키는 설치 위치 (다운로드 폴더에서 실행해도 여기로 복사해 둠)</summary>
    public static string InstallPath => Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "Programs", "ClaNotiNow", "ClaNotiNow.exe");

    [STAThread]
    public static int Main(string[] args)
    {
        string cmd = args.Length > 0 ? args[0].ToLowerInvariant() : "";
        switch (cmd)
        {
            case "hook": return Hook();
            case "statusline": return StatusLine();
            case "test": return Test();
            case "decode": return Decode(args.Length > 1 ? args[1] : Console.In.ReadToEnd());
            case "send":      // (개발용) stdin 의 알림 JSON 을 그대로 보냄 (데모 · 시험)
            {
                var a = Alert.FromJson(new StreamReader(Console.OpenStandardInput(), new UTF8Encoding(false)).ReadToEnd());
                string r = Relay.SendAsync(a, Config.Load()).GetAwaiter().GetResult();
                Log.Write($"{a.Kind,-5} {r} · {a.Title}");
                return r == "보냄" ? 0 : 1;
            }
            case "shot":      // (개발용) 설정 창을 화면 밖에서 그려 PNG 로 저장
            {
                ApplicationConfiguration.Initialize();
                using var f = new MainForm { StartPosition = FormStartPosition.Manual, Location = new System.Drawing.Point(-4000, -4000), ShowInTaskbar = false };
                f.Show(); Application.DoEvents(); Thread.Sleep(300); Application.DoEvents();
                using var bmp = new System.Drawing.Bitmap(f.Width, f.Height);
                f.DrawToBitmap(bmp, new System.Drawing.Rectangle(0, 0, f.Width, f.Height));
                bmp.Save(args[1], System.Drawing.Imaging.ImageFormat.Png);
                return 0;
            }
            case "preview":   // (개발용) transcript 하나로 만든 알림을 보내지 않고 출력
            {
                Console.OutputEncoding = Encoding.UTF8;
                var t = Transcript.Read(args[1]);
                int dur = t.Start is { } s && t.End is { } e ? (int)(e - s).TotalSeconds : 0;
                Console.WriteLine(Composer.FromTurn(t, null, dur, true).ToJson());
                return 0;
            }
        }
        ApplicationConfiguration.Initialize();
        Application.Run(new MainForm());
        return 0;
    }

    static int Hook()
    {
        string raw = "";
        try
        {
            using (var stdin = Console.OpenStandardInput())
            using (var sr = new StreamReader(stdin, new UTF8Encoding(false)))
                raw = sr.ReadToEnd();
            var h = HookInput.Parse(raw);
            var cfg = Config.Load();
            Alert a;
            using (Lock()) a = Composer.OnHook(h, cfg.Rules, new Tracker(Path.Combine(Config.StateDir, "state")));
            if (a == null) return 0;
            string r = Relay.SendAsync(a, cfg).GetAwaiter().GetResult();
            Log.Write($"{a.Kind,-5} {r} · {a.Title} · {Composer.Cut(a.Body, 80)}");
        }
        catch (Exception ex)
        {
            Log.Write("오류 " + ex.GetType().Name + ": " + ex.Message);
        }
        return 0;   // 알림이 실패해도 Claude 작업은 막지 않는다
    }

    /// <summary>여러 세션의 후크가 동시에 돌 때 상태 파일을 한 번에 하나씩만 고치도록</summary>
    static IDisposable Lock()
    {
        var m = new Mutex(false, @"Local\ClaNotiNow.state");
        try { m.WaitOne(TimeSpan.FromSeconds(5)); } catch (AbandonedMutexException) { }
        return new Releaser(m);
    }
    sealed class Releaser(Mutex m) : IDisposable { public void Dispose() { try { m.ReleaseMutex(); } catch { } m.Dispose(); } }

    /// <summary>Claude Code statusline: 사용량을 기록 · 알리고, 짧은 상태 한 줄을 출력한다</summary>
    static int StatusLine()
    {
        try
        {
            string raw;
            using (var sr = new StreamReader(Console.OpenStandardInput(), new UTF8Encoding(false))) raw = sr.ReadToEnd();
            var status = System.Text.Json.Nodes.JsonNode.Parse(raw) as System.Text.Json.Nodes.JsonObject;
            var cfg = Config.Load();
            List<Alert> alerts;
            using (Lock()) alerts = UsageWatch.OnStatus(status, cfg.Rules, Config.StateDir);
            var u = UsageWatch.Parse(status);
            var o = new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false)) { AutoFlush = true };
            o.Write(u != null ? "🔔 " + UsageWatch.Line(u) : "🔔 ClaNotiNow");
            o.Flush();
            foreach (var a in alerts)
            {
                string r = Relay.SendAsync(a, cfg).GetAwaiter().GetResult();
                Log.Write($"{a.Kind,-5} {r} · {a.Title} {UsageWatch.Line(a.Usage)}");
            }
        }
        catch (Exception ex) { Log.Write("statusline 오류 " + ex.Message); }
        return 0;
    }

    public static Alert TestAlert() => new()
    {
        Kind = "test", Title = "🔔 ClaNotiNow 테스트", Session = "테스트",
        Body = $"{Environment.MachineName} 의 ClaNotiNow 와 연결되었습니다. Claude Code 가 일을 마치면 이렇게 알려 드립니다.",
        How = "⏱ 3분 12초 · 파일 2개 수정 (Program.cs, README.md) · 명령 4번 실행",
        Ask = "변경 사항을 커밋할까요?", Options = new() { "커밋", "나중에" },
    };

    static int Test()
    {
        var cfg = Config.Load();
        string r = Relay.SendAsync(TestAlert(), cfg).GetAwaiter().GetResult();
        Log.Write("test  " + r);
        Console.WriteLine(r);
        return r == "보냄" ? 0 : 1;
    }

    static int Decode(string msg)
    {
        var cfg = Config.Load();
        Console.OutputEncoding = Encoding.UTF8;
        Console.WriteLine(Relay.Open(msg.Trim(), cfg.KeyBytes).ToJson());
        return 0;
    }
}
