// ClaNotiNow: Claude Code 가 일을 마치면 폰으로 알림
//   ClaNotiNow.exe            설정 창 (페어링 QR · 후크 설치 · 알림 규칙 · 테스트)
//   ClaNotiNow.exe hook       Claude Code 후크 (stdin 으로 이벤트 JSON) → 필요하면 폰으로 보냄. 늘 0 으로 끝남
//   ClaNotiNow.exe test       테스트 알림 한 건 보내기
//   ClaNotiNow.exe done [내용]              '모든 작업이 끝났을 때' 알림을 지금 보내기
//   ClaNotiNow.exe alldone [on|off|text <띄울 말>|text --reset]   그 알림 켜기 · 끄기 · 말 바꾸기 (아무것도 없으면 지금 설정)
//   ClaNotiNow.exe mode installed|portable|decknow   실행 방식 바꾸기 (창 없이)
//   ClaNotiNow.exe uninstall  설치형 제거 ('설정 › 앱'의 제거 버튼이 부름)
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
            case "done": return Send(Composer.AllDoneNow(Config.Load().Rules, string.Join(" ", args.Skip(1))));
            case "alldone": return AllDone(args.Skip(1).ToArray());
            case "apply-update": return ApplyUpdate(args);
            case "mode": return SetMode(args.Length > 1 ? args[1].ToLowerInvariant() : "");
            case "uninstall": return Uninstall(args.Contains("--quiet"));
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
                ApplyTheme(args.Length > 3 ? args[3] : Config.Load().Theme);
                ReopenPage = args.Length > 2 ? args[2] : null;
                using var f = new MainForm { StartPosition = FormStartPosition.Manual, Location = new System.Drawing.Point(-4000, -4000), ShowInTaskbar = false };
                f.Show(); Application.DoEvents(); Thread.Sleep(300); Application.DoEvents();
                using var bmp = new System.Drawing.Bitmap(f.Width, f.Height);
                f.DrawToBitmap(bmp, new System.Drawing.Rectangle(0, 0, f.Width, f.Height));
                bmp.Save(args[1], System.Drawing.Imaging.ImageFormat.Png);
                return 0;
            }
            case "shot-setup":   // (개발용) 처음 설정 마법사의 한 단계를 화면 밖에서 그려 PNG 로: shot-setup <png> <단계 0~5> [테마]
            {
                ApplicationConfiguration.Initialize();
                var cfg = Config.Load();
                ApplyTheme(args.Length > 3 ? args[3] : cfg.Theme);
                using var f = new SetupForm(cfg, RunMode.Current(cfg), true) { StartPosition = FormStartPosition.Manual, Location = new System.Drawing.Point(-4000, -4000), ShowInTaskbar = false };
                f.Show(); f.ShowStep(args.Length > 2 ? int.Parse(args[2]) : 0);
                Application.DoEvents(); Thread.Sleep(300); Application.DoEvents();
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
        while (true)
        {
            ApplyTheme(Config.Load().Theme);
            var form = new MainForm();
            Application.Run(form);
            if (!form.RestartRequested) break;   // 테마를 바꾸면 새 테마로 창을 다시 연다
        }
        return 0;
    }

    /// <summary>창 테마: system(Windows 설정 따라가기) · dark · light</summary>
    static void ApplyTheme(string theme)
    {
        Pal.Cur = Pal.For(theme);   // 심플 라이트 · 심플 다크 (Now 앱 공통)
        Application.SetColorMode(Pal.Cur.Dark ? SystemColorMode.Dark : SystemColorMode.Classic);   // 스크롤바 · 입력 칸 · 대화 상자
    }

    /// <summary>테마를 바꿔 창을 다시 열 때 보여 줄 페이지</summary>
    public static string ReopenPage;

    static int SetMode(string m)
    {
        var c = Config.Load();
        try
        {
            switch (m)
            {
                case RunMode.Installed: RunMode.ToInstalled(c); break;
                case RunMode.Portable: RunMode.ToPortable(c); break;
                case RunMode.DeckNow:
                    if (RunMode.ProbeDeckNow().GetAwaiter().GetResult() != "ok") { Console.Error.WriteLine("DeckNow 가 꺼져 있거나 플러그인이 없는 버전입니다"); return 2; }
                    RunMode.ToDeckNow(c); break;
                default: Console.Error.WriteLine("mode installed|portable|decknow"); return 1;
            }
            Console.WriteLine("실행 방식: " + RunMode.Label(m) + " · 후크 " + HookSetup.Installed(m == RunMode.DeckNow ? RunMode.DeckMarker : Marker) + "/" + HookSetup.Events.Length
                + " · statusLine " + HookSetup.StatusLine(m == RunMode.DeckNow ? RunMode.DeckMarker : Marker));
            return 0;
        }
        catch (Exception ex) { Console.Error.WriteLine(ex.Message); return 1; }
    }

    static int Uninstall(bool quiet)
    {
        if (!quiet)
        {
            ApplicationConfiguration.Initialize();
            if (MessageBox.Show("ClaNotiNow 를 제거할까요?\n\nClaude Code 후크와 설정 · 기록을 지웁니다. 폰 앱은 폰에서 따로 지워 주세요.", "ClaNotiNow 제거",
                    MessageBoxButtons.OKCancel, MessageBoxIcon.Question) != DialogResult.OK) return 1;
        }
        try { RunMode.Uninstall(); }
        catch (Exception ex) { if (!quiet) MessageBox.Show("제거하지 못했습니다: " + ex.Message, "ClaNotiNow"); return 1; }
        if (!quiet) MessageBox.Show("제거했습니다.", "ClaNotiNow");
        return 0;
    }

    /// <summary>
    /// 업데이트 적용: 받은 새 파일이 "apply-update 〈옛 창 pid〉 〈옛 실행 파일〉" 로 실행된다.
    /// 옛 창이 닫히길 기다렸다가 옛 실행 파일과 후크 설치 위치(있으면)를 자기 자신으로 덮어쓰고, 새 버전 창을 연다.
    /// 후크가 마침 실행 중이면 파일이 잠겨 있을 수 있어 몇 번 다시 해 본다.
    /// </summary>
    static int ApplyUpdate(string[] args)
    {
        string me = Environment.ProcessPath ?? Application.ExecutablePath;
        try
        {
            if (args.Length > 1 && int.TryParse(args[1], out int pid))
                try { using var p = System.Diagnostics.Process.GetProcessById(pid); p.WaitForExit(15000); } catch { }
            var targets = new List<string>();
            if (args.Length > 2) targets.Add(Path.GetFullPath(args[2]));
            if (File.Exists(InstallPath) && !targets.Contains(InstallPath, StringComparer.OrdinalIgnoreCase)) targets.Add(InstallPath);
            string open = null;
            foreach (var t in targets)
            {
                if (string.Equals(t, me, StringComparison.OrdinalIgnoreCase)) continue;
                for (int i = 0; ; i++)
                {
                    try { File.Copy(me, t, true); open ??= t; break; }
                    catch (IOException) when (i < 40) { Thread.Sleep(250); }
                    catch (UnauthorizedAccessException) when (i < 40) { Thread.Sleep(250); }
                }
            }
            Log.Write($"업데이트 {Version} 설치 · " + string.Join(", ", targets));
            System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(open ?? me) { UseShellExecute = false });
            return 0;
        }
        catch (Exception ex)
        {
            Log.Write("업데이트 오류 " + ex.Message);
            ApplicationConfiguration.Initialize();
            MessageBox.Show("업데이트를 마치지 못했습니다: " + ex.Message + "\n\nClaNotiNow 를 다시 열어 업데이트를 한 번 더 눌러 주세요.", "ClaNotiNow");
            return 1;
        }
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

    /// <summary>'모든 작업이 끝났을 때' 알림 설정을 명령줄에서</summary>
    static int AllDone(string[] a)
    {
        Console.OutputEncoding = Encoding.UTF8;
        var c = Config.Load();
        switch (a.Length == 0 ? "" : a[0].ToLowerInvariant())
        {
            case "": break;
            case "on": c.Rules.AllDoneAlert = true; c.Save(); break;
            case "off": c.Rules.AllDoneAlert = false; c.Save(); break;
            case "text" when a.Length > 1: c.Rules.AllDoneText = a[1] == "--reset" ? Rules.AllDoneDefault : string.Join(" ", a.Skip(1)); c.Rules.AllDoneText = c.Rules.AllDoneTitle(); c.Save(); break;
            default: Console.Error.WriteLine("alldone [on|off|text <띄울 말>|text --reset]"); return 1;
        }
        Console.WriteLine((c.Rules.AllDoneAlert ? "켜짐 · " : "꺼짐 · ") + c.Rules.AllDoneTitle());
        return 0;
    }

    static int Test() => Send(TestAlert());
    static int Send(Alert a)
    {
        var cfg = Config.Load();
        string r = Relay.SendAsync(a, cfg).GetAwaiter().GetResult();
        Log.Write($"{a.Kind,-5} {r} · {a.Title}");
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
