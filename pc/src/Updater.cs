// 업데이트: 확인 · 받기 · 창은 UpdateCore.cs (앱 안에서 끝남). 여기는 하루 한 번 확인 표시와 교체 시작.
//   새 ClaNotiNow.exe 를 "apply-update" 로 실행하면 이 창이 닫히길 기다렸다가 지금 실행 파일과 후크 설치 위치를 덮어쓰고 다시 연다 (Program.ApplyUpdate).
using System.Diagnostics;

namespace ClaNotiNow;

public static class Updater
{
    public const string Repo = "kgy9948/PingMen";
    public const string ReleasesUrl = "https://github.com/" + Repo + "/releases";

    public static Version Current => System.Version.TryParse(Program.Version, out var v) ? new Version(v.Major, v.Minor, Math.Max(0, v.Build)) : new Version(0, 0, 0);

    static string StampPath => Path.Combine(Config.StateDir, "update-check.txt");
    /// <summary>자동 확인 차례인지 (20시간에 한 번)</summary>
    public static bool Due()
    {
        try { return !File.Exists(StampPath) || (DateTime.UtcNow - File.GetLastWriteTimeUtc(StampPath)).TotalHours >= 20; }
        catch { return true; }
    }
    public static void MarkChecked(string ver)
    {
        try { Directory.CreateDirectory(Config.StateDir); File.WriteAllText(StampPath, ver ?? ""); } catch { }
    }

    /// <summary>받은 새 파일에게 교체를 맡기고, 이 창은 닫는다</summary>
    public static void Launch(string newExe)
    {
        string me = Path.GetFullPath(Application.ExecutablePath);
        var psi = new ProcessStartInfo(newExe) { UseShellExecute = false, ArgumentList = { "apply-update", Environment.ProcessId.ToString(), me } };
        if (!Config.Load().Relaunch) psi.ArgumentList.Add("no-open");   // 설정 '업데이트한 뒤 다시 켜기' 를 끈 경우
        Process.Start(psi);
    }
}
