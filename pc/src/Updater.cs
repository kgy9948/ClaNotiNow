// 업데이트 확인: GitHub 저장소(kgy9948/ClaNotiNow)의 최신 릴리스와 지금 버전을 비교한다.
//   창을 열 때 하루(20시간)에 한 번 자동 확인 + '업데이트 확인' 버튼
//   '받아서 설치': 새 ClaNotiNow.exe 를 %TEMP%\ClaNotiNow-update 에 받고, 그 파일을 "apply-update" 로 실행한다.
//   새 파일이 이 창이 닫히길 기다렸다가 지금 실행 파일과 후크 설치 위치를 덮어쓰고 다시 연다 (Program.ApplyUpdate).
using System.Diagnostics;
using System.Net.Http.Headers;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;

namespace ClaNotiNow;

public static class Updater
{
    public const string Repo = "kgy9948/ClaNotiNow";
    public const string ReleasesUrl = "https://github.com/" + Repo + "/releases";

    public sealed class Release
    {
        public string Tag = "", Url = ReleasesUrl, Notes = "", ExeUrl, Error;
        public long ExeSize;
        public Version Ver;
        public bool Newer => Ver != null && Ver > Current;
        public string VerText => Ver?.ToString(3) ?? Tag;
    }

    public static Version Current => System.Version.TryParse(Program.Version, out var v) ? new Version(v.Major, v.Minor, Math.Max(0, v.Build)) : new Version(0, 0, 0);

    static readonly HttpClient Http = MakeClient();
    static HttpClient MakeClient()
    {
        var h = new HttpClient { Timeout = TimeSpan.FromSeconds(60) };
        h.DefaultRequestHeaders.UserAgent.Add(new ProductInfoHeaderValue("ClaNotiNow", Program.Version));
        return h;
    }

    public static Version Parse(string tag)
    {
        var m = Regex.Match(tag ?? "", @"(\d+)\.(\d+)(?:\.(\d+))?");
        return m.Success ? new Version(int.Parse(m.Groups[1].Value), int.Parse(m.Groups[2].Value), m.Groups[3].Success ? int.Parse(m.Groups[3].Value) : 0) : null;
    }

    public static async Task<Release> LatestAsync()
    {
        var r = new Release();
        try
        {
            var site = await SiteReleases.Latest(Http, Repo.Substring(Repo.IndexOf('/') + 1));   // 사이트 releases.json 먼저
            if (site != null) return Fill(r, site);
            using var req = new HttpRequestMessage(HttpMethod.Get, $"https://api.github.com/repos/{Repo}/releases/latest");
            req.Headers.Accept.ParseAdd("application/vnd.github+json");
            using var resp = await Http.SendAsync(req);
            if ((int)resp.StatusCode == 404) { r.Error = "GitHub 에 아직 릴리스가 없습니다"; return r; }
            if ((int)resp.StatusCode == 403) { r.Error = "GitHub 요청 한도를 넘었습니다. 잠시 뒤 다시 확인하세요"; return r; }
            if (!resp.IsSuccessStatusCode) { r.Error = "HTTP " + (int)resp.StatusCode; return r; }
            return Fill(r, JsonNode.Parse(await resp.Content.ReadAsStringAsync()));
        }
        catch (Exception ex) { r.Error = ex.Message; }
        return r;
    }

    /// <summary>릴리스 JSON (GitHub API 또는 사이트 releases.json 의 한 항목) 에서 정보 채우기</summary>
    static Release Fill(Release r, JsonNode j)
    {
        r.Tag = (string)j?["tag_name"] ?? "";
        r.Ver = Parse(r.Tag);
        if ((string)j?["html_url"] is { Length: > 0 } u) r.Url = u;
        r.Notes = (string)j?["body"] ?? "";
        if (j?["assets"] is JsonArray assets)
            foreach (var a in assets)
                if (((string)a?["name"] ?? "").EndsWith(".exe", StringComparison.OrdinalIgnoreCase))
                { r.ExeUrl = (string)a["browser_download_url"]; r.ExeSize = (long?)a["size"] ?? 0; }
        if (r.Ver == null) r.Error = "릴리스 태그에서 버전을 읽지 못했습니다: " + r.Tag;
        return r;
    }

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

    /// <summary>새 실행 파일을 받는다 (진행률 0~100)</summary>
    public static async Task<string> DownloadAsync(Release r, IProgress<int> progress)
    {
        if (r.ExeUrl == null) throw new InvalidOperationException("이 릴리스에는 PC 실행 파일(.exe)이 없습니다");
        string dir = Path.Combine(Path.GetTempPath(), "ClaNotiNow-update");
        Directory.CreateDirectory(dir);
        string path = Path.Combine(dir, $"ClaNotiNow-{r.VerText}.exe"), part = path + ".part";
        using (var resp = await Http.GetAsync(r.ExeUrl, HttpCompletionOption.ResponseHeadersRead))
        {
            resp.EnsureSuccessStatusCode();
            long total = resp.Content.Headers.ContentLength ?? r.ExeSize, done = 0; int last = -1;
            await using var src = await resp.Content.ReadAsStreamAsync();
            await using var dst = File.Create(part);
            var buf = new byte[81920]; int n;
            while ((n = await src.ReadAsync(buf)) > 0)
            {
                await dst.WriteAsync(buf.AsMemory(0, n)); done += n;
                if (total > 0 && (int)(done * 100 / total) is var p && p != last) { last = p; progress?.Report(p); }
            }
            if (total > 0 && done != total) throw new IOException($"받은 크기가 맞지 않습니다 ({done} / {total})");
        }
        File.Move(part, path, true);
        return path;
    }

    /// <summary>받은 새 파일에게 교체를 맡기고, 이 창은 닫는다</summary>
    public static void Launch(string newExe)
    {
        string me = Path.GetFullPath(Application.ExecutablePath);
        Process.Start(new ProcessStartInfo(newExe) { UseShellExecute = false, ArgumentList = { "apply-update", Environment.ProcessId.ToString(), me } });
    }
}
