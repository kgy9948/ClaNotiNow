// 실행 방식: 설치형 · 포터블 · DeckNow 플러그인
//   설치형   %LOCALAPPDATA%\Programs\ClaNotiNow\ClaNotiNow.exe 로 복사, 시작 메뉴 바로가기, '설치된 앱' 목록에서 제거 가능.
//            설정은 %APPDATA%\ClaNotiNow, 기록은 %LOCALAPPDATA%\ClaNotiNow. 후크는 설치 위치의 exe 를 부른다.
//   포터블   지금 exe 가 있는 폴더에 config.json · 기록을 둔다 (ReNow 와 같은 규칙). 후크는 지금 exe 를 부른다 (exe 를 옮기면 다시 설정).
//   DeckNow  이 PC 의 DeckNow 가 알림을 보낸다 (DeckNow 앱 › 설정 › 실험실 › Claude Code 알림). 후크는 curl 로 DeckNow 에 넘긴다.
//            ClaNotiNow 폰 앱 대신 DeckNow 앱이 알림을 띄우고, 알림 규칙도 DeckNow 앱에서 고른다.
// 방식을 바꿀 때 페어링 키는 그대로 옮기므로 폰을 다시 연결할 필요가 없다.
using System.Diagnostics;
using System.Net.Http;
using System.Text.Json.Nodes;
using Microsoft.Win32;

namespace ClaNotiNow;

public static class RunMode
{
    public const string Installed = "installed", Portable = "portable", DeckNow = "decknow";
    public const string DeckMarker = "deck-claude";
    static string UninstallKey => (Config.TestRoot != null ? @"Software\NowTest\" : @"Software\Microsoft\Windows\CurrentVersion\Uninstall\") + "PingMen";

    public static string Label(string m) => m switch
    {
        Installed => "설치형", Portable => "포터블", DeckNow => "TapDeck 플러그인", _ => "아직 고르지 않음",
    };

    /// <summary>지금 실행 방식. 포터블 폴더면 포터블, 아니면 설정에 적힌 방식 (없으면 후크 상태로 짐작)</summary>
    public static string Current(Config c)
    {
        if (Config.IsPortable) return c.Mode == DeckNow ? DeckNow : Portable;
        if (c.Mode is Installed or DeckNow) return c.Mode;
        if (HookSetup.Installed(DeckMarker) > 0) return DeckNow;
        return null;
    }

    static string StartMenuLink => Path.Combine(Config.Folder(Environment.SpecialFolder.Programs), "PingMen.lnk");
    public static bool InstalledCopyExists => File.Exists(Program.InstallPath);
    static bool RunningFromInstallPath => string.Equals(Path.GetFullPath(Environment.ProcessPath ?? Application.ExecutablePath), Program.InstallPath, StringComparison.OrdinalIgnoreCase);

    /// <summary>이름이 바뀐 뒤 한 번: 걸려 있던 후크 · 시작 메뉴 · 제거 항목을 새 이름의 exe 로. 걸려 있지 않던 것은 새로 만들지 않음</summary>
    public static void FromOldName(string exe = null)
    {
        try
        {
            string oldKey = UninstallKey.Replace("PingMen", "ClaNotiNow"), oldLink = Path.Combine(Path.GetDirectoryName(StartMenuLink)!, "ClaNotiNow.lnk");
            if (File.Exists(Program.OldInstallPath) && !File.Exists(Program.InstallPath) && string.Equals(Path.GetFullPath(exe ?? Environment.ProcessPath!), Program.OldInstallPath, StringComparison.OrdinalIgnoreCase)) CopyWithRetry(Environment.ProcessPath!, Program.InstallPath);
            if (File.Exists(Program.InstallPath))
            {
                bool had; using (var k = Registry.CurrentUser.OpenSubKey(oldKey)) had = k != null;
                if (had) { RegisterUninstall(); Registry.CurrentUser.DeleteSubKeyTree(oldKey, false); }
                if (File.Exists(oldLink)) { CreateShortcut(); if (File.Exists(StartMenuLink)) File.Delete(oldLink); }
            }
            // 후크: 옛 이름의 exe 를 부르고 있고 같은 폴더에 새 exe 가 있으면 그것으로
            string c = HookSetup.InstalledCommand(Program.Marker); var m = System.Text.RegularExpressions.Regex.Match(c ?? "", "^\"([^\"]+)\"");
            if (!m.Success) return;
            string was = Path.GetFullPath(m.Groups[1].Value), now = Path.Combine(Path.GetDirectoryName(was)!, "PingMen.exe");
            if (!Path.GetFileName(was).Equals("ClaNotiNow.exe", StringComparison.OrdinalIgnoreCase) || !File.Exists(now)) return;
            HookSetup.Install(Quote(now) + " hook", Program.Marker, HookSetup.StatusLine(Program.Marker) == "ours" ? Quote(now) + " statusline" : null);
            Log.Write("후크를 새 이름의 exe 로 바꿈 · " + now);
        }
        catch (Exception ex) { Log.Write("옛 이름 이어받기 오류 " + ex.Message); }
    }
    /// <summary>옛 이름의 exe 를 아직 남겨 둘까: 새 버전의 사본으로 놓인 지 7일이 안 됐거나 (열려 있는 세션이 부름) 후크가 아직 그것을 부름</summary>
    public static bool OldExeInUse()
    {
        string old = Path.Combine(Config.ExeDir, "ClaNotiNow.exe"), stamp = Path.Combine(Config.StateDir, "old-name.txt");
        if (!File.Exists(old)) return false;
        if (!File.Exists(stamp)) { Directory.CreateDirectory(Config.StateDir); File.WriteAllText(stamp, "옛 이름의 exe 를 새 버전으로 바꾼 날. 7일 뒤에 지웁니다."); return true; }
        return DateTime.UtcNow - File.GetLastWriteTimeUtc(stamp) < TimeSpan.FromDays(7) || (HookSetup.InstalledCommand(Program.Marker) ?? "").Contains("ClaNotiNow.exe", StringComparison.OrdinalIgnoreCase);
    }

    /// <summary>후크가 불러야 할 실행 파일 (설치형 = 설치 위치, 포터블 = 지금 exe)</summary>
    public static string HookExe(string mode) => mode == Portable ? Path.GetFullPath(Environment.ProcessPath ?? Application.ExecutablePath) : Program.InstallPath;

    static string Quote(string exe) => $"\"{exe.Replace('\\', '/')}\"";

    /// <summary>ClaNotiNow 후크를 exe 에 걸고, DeckNow 후크는 뗀다. settings.json 백업 경로를 돌려줌</summary>
    static string HookTo(string exe)
    {
        HookSetup.Uninstall(DeckMarker);
        return HookSetup.Install(Quote(exe) + " hook", Program.Marker, Quote(exe) + " statusline");
    }

    // ── 설치형 ──
    public static string ToInstalled(Config c)
    {
        if (!RunningFromInstallPath)
        {
            Directory.CreateDirectory(Path.GetDirectoryName(Program.InstallPath)!);
            CopyWithRetry(Environment.ProcessPath ?? Application.ExecutablePath, Program.InstallPath);
        }
        bool wasPortable = Config.IsPortable;
        c.Mode = Installed;
        c.SaveTo(Config.AppDataDir);
        if (wasPortable) RemovePortableFiles(Config.ExeDir);
        CreateShortcut();
        RegisterUninstall();
        string backup = HookTo(Program.InstallPath);
        Log.Write("실행 방식: 설치형 · " + Program.InstallPath);
        return backup;
    }

    // ── 포터블 ──
    public static string ToPortable(Config c)
    {
        if (RunningFromInstallPath)
            throw new InvalidOperationException("설치 폴더에서는 포터블로 바꿀 수 없습니다. PingMen.exe 를 원하는 폴더에 복사해 그 파일을 실행한 뒤 다시 고르세요.");
        c.Mode = Portable;
        c.SaveTo(Config.ExeDir);
        string backup = HookTo(HookExe(Portable));
        RemoveInstalledCopy(keepAppData: false);
        Log.Write("실행 방식: 포터블 · " + Config.ExeDir);
        return backup;
    }

    // ── DeckNow 플러그인 ──
    /// <summary>DeckNow 포트 (%APPDATA%\PCLink\config.json 의 Port, 없으면 48101)</summary>
    public static int DeckPort
    {
        get
        {
            try
            {
                string f = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "PCLink", "config.json");
                if (File.Exists(f) && JsonNode.Parse(File.ReadAllText(f).TrimStart('﻿'))?["Port"] is JsonValue v && v.TryGetValue<int>(out int p) && p > 0) return p;
            }
            catch { }
            return 48101;
        }
    }

    /// <summary>DeckNow 가 플러그인을 받을 수 있는지: "ok" · "old"(플러그인 없는 버전) · "off"(꺼져 있음)</summary>
    public static async Task<string> ProbeDeckNow()
    {
        try
        {
            using var h = new HttpClient { Timeout = TimeSpan.FromSeconds(3) };
            using var r = await h.PostAsync($"http://127.0.0.1:{DeckPort}/local/{DeckMarker}/statusline", new StringContent("{}"));
            return r.IsSuccessStatusCode ? "ok" : "old";
        }
        catch { return "off"; }
    }

    public static string ToDeckNow(Config c)
    {
        string url = $"http://127.0.0.1:{DeckPort}/local/{DeckMarker}/";
        HookSetup.Uninstall(Program.Marker);
        string backup = HookSetup.Install($"curl -s -m 5 --data-binary @- {url}hook", DeckMarker, $"curl -s -m 3 --data-binary @- {url}statusline");
        c.Mode = DeckNow;
        c.Save();
        Log.Write("실행 방식: TapDeck 플러그인 · " + url);
        return backup;
    }

    // ── 정리 ──
    static void RemovePortableFiles(string dir)
    {
        foreach (var f in new[] { "config.json", "config.json.bak", "log.txt", "usage.json" })
            try { File.Delete(Path.Combine(dir, f)); } catch { }
        try { Directory.Delete(Path.Combine(dir, "state"), true); } catch { }
    }

    /// <summary>설치형 흔적 지우기: 바로가기 · 제거 항목 · 설치된 exe (지금 실행 중이면 남김)</summary>
    static void RemoveInstalledCopy(bool keepAppData)
    {
        try { File.Delete(StartMenuLink); } catch { }
        try { Registry.CurrentUser.DeleteSubKeyTree(UninstallKey, false); } catch { }
        if (!RunningFromInstallPath)
        {
            foreach (var f in new[] { Program.InstallPath, Program.OldInstallPath }) try { File.Delete(f); } catch { }
            try { Directory.Delete(Path.GetDirectoryName(Program.InstallPath)!, false); } catch { }
        }
        if (!keepAppData)
        {
            try { Directory.Delete(Config.AppDataDir, true); } catch { }
            try { Directory.Delete(Config.LocalStateDir, true); } catch { }
        }
    }

    static void CopyWithRetry(string from, string to)
    {
        for (int i = 0; ; i++)
        {
            try { File.Copy(from, to, true); return; }
            catch (IOException) when (i < 20) { Thread.Sleep(250); }
        }
    }

    static void CreateShortcut()
    {
        try
        {
            var t = Type.GetTypeFromProgID("WScript.Shell");
            if (t == null) return;
            dynamic sh = Activator.CreateInstance(t)!;
            dynamic lnk = sh.CreateShortcut(StartMenuLink);
            lnk.TargetPath = Program.InstallPath;
            lnk.WorkingDirectory = Path.GetDirectoryName(Program.InstallPath);
            lnk.IconLocation = Program.InstallPath + ",0";
            lnk.Description = "Claude Code 작업 완료 알림";
            lnk.Save();
        }
        catch (Exception ex) { Log.Write("바로가기 오류 " + ex.Message); }
    }

    static void RegisterUninstall()
    {
        try
        {
            using var k = Registry.CurrentUser.CreateSubKey(UninstallKey);
            k.SetValue("DisplayName", "PingMen");
            k.SetValue("DisplayVersion", Program.Version);
            k.SetValue("Publisher", "kgy9948 (NAMU.LABS)");
            k.SetValue("DisplayIcon", Program.InstallPath + ",0");
            k.SetValue("InstallLocation", Path.GetDirectoryName(Program.InstallPath)!);
            k.SetValue("UninstallString", $"\"{Program.InstallPath}\" uninstall");
            k.SetValue("URLInfoAbout", "https://kgy9948.github.io/PingMen/");
            k.SetValue("NoModify", 1, RegistryValueKind.DWord);
            k.SetValue("NoRepair", 1, RegistryValueKind.DWord);
            k.SetValue("EstimatedSize", (int)(new FileInfo(Program.InstallPath).Length / 1024), RegistryValueKind.DWord);
        }
        catch (Exception ex) { Log.Write("제거 항목 등록 오류 " + ex.Message); }
    }

    /// <summary>'설치된 앱'에서 제거: 후크 · 바로가기 · 제거 항목 · 설정을 지우고, 설치 폴더는 이 프로세스가 끝난 뒤 지운다</summary>
    public static void Uninstall()
    {
        HookSetup.Uninstall(Program.Marker);
        RemoveInstalledCopy(keepAppData: false);
        string dir = Path.GetDirectoryName(Program.InstallPath)!;
        if (Directory.Exists(dir))
            Process.Start(new ProcessStartInfo("cmd.exe", $"/c ping 127.0.0.1 -n 3 > nul & rmdir /s /q \"{dir}\"")
                { CreateNoWindow = true, UseShellExecute = false, WindowStyle = ProcessWindowStyle.Hidden });
    }
}
