// 설정 창: 페어링 QR · Claude Code 후크 설치 · 알림 규칙 · 테스트 · 최근 기록
using System.Diagnostics;
using System.Drawing;
using ClaNotiNow.Core;
using QRCoder;

namespace ClaNotiNow;

public sealed class MainForm : Form
{
    readonly Config _cfg = Config.Load();
    readonly PictureBox _qr = new() { Size = new Size(260, 260), SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.White };
    readonly Label _hookState = new() { AutoSize = true, MaximumSize = new Size(500, 0) };
    readonly ListBox _log = new() { Dock = DockStyle.Fill, IntegralHeight = false, HorizontalScrollbar = true };
    readonly RadioButton _all = new() { Text = "진행 중인 세션이 모두 끝났을 때 한 번 (묶어서)", AutoSize = true };
    readonly RadioButton _each = new() { Text = "세션 하나가 끝날 때마다", AutoSize = true };
    readonly CheckBox _perm = new() { Text = "권한 확인을 기다릴 때도 알림", AutoSize = true };
    readonly CheckBox _content = new() { Text = "요약 · 질문 내용을 알림에 넣기 (끄면 제목만)", AutoSize = true };
    readonly NumericUpDown _min = new() { Minimum = 0, Maximum = 3600, Width = 70 };
    readonly TextBox _server = new() { Width = 260 };
    readonly Label _upd = new() { AutoSize = true, MaximumSize = new Size(270, 0), Text = "지금 버전 " + Program.Version };
    readonly Button _updCheck = Btn("업데이트 확인", null);
    readonly Button _updGet = Btn("받아서 설치", null, primary: true);
    Updater.Release _rel;
    static readonly Color Accent = Color.FromArgb(0x2E, 0x8B, 0x57);

    public MainForm()
    {
        Text = "ClaNotiNow " + Program.Version;
        Font = new Font("Malgun Gothic", 9.5f);
        ClientSize = new Size(860, 760);
        MinimumSize = new Size(800, 640);
        StartPosition = FormStartPosition.CenterScreen;
        try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

        var root = new TableLayoutPanel { Dock = DockStyle.Fill, ColumnCount = 2, RowCount = 3, Padding = new Padding(14) };
        root.ColumnStyles.Add(new ColumnStyle(SizeType.Absolute, 290));
        root.ColumnStyles.Add(new ColumnStyle(SizeType.Percent, 100));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.AutoSize));
        root.RowStyles.Add(new RowStyle(SizeType.Percent, 100));
        Controls.Add(root);

        var head = new Label
        {
            Text = "Claude Code 가 일을 마치면 폰으로 알려 줍니다. 무엇을 어떻게 끝냈는지, 남은 질문 · 후속 작업이 있는지도 함께 보냅니다.",
            AutoSize = true, MaximumSize = new Size(780, 0), Margin = new Padding(0, 0, 0, 10),
        };
        root.Controls.Add(head, 0, 0); root.SetColumnSpan(head, 2);

        // ── 왼쪽: 페어링
        var left = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, WrapContents = false };
        left.Controls.Add(Title("1. 폰 연결"));
        left.Controls.Add(new Label { Text = "폰에 ClaNotiNow 앱을 설치하고 'QR 찍기'로 이 코드를 찍으세요.", AutoSize = true, MaximumSize = new Size(270, 0) });
        left.Controls.Add(_qr);
        var pairBtns = new FlowLayoutPanel { AutoSize = true };
        pairBtns.Controls.Add(Btn("코드 복사", (_, _) => { Clipboard.SetText(_cfg.PairUri); Toast("페어링 코드를 복사했습니다. 폰 앱의 '코드 붙여넣기'에 넣으세요."); }));
        pairBtns.Controls.Add(Btn("새 키 만들기", (_, _) =>
        {
            if (MessageBox.Show(this, "새 비밀 주소와 암호 키를 만듭니다. 이미 연결한 폰은 다시 QR 을 찍어야 합니다.", "ClaNotiNow", MessageBoxButtons.OKCancel) != DialogResult.OK) return;
            _cfg.NewKeys(); _cfg.Save(); DrawQr();
        }));
        left.Controls.Add(pairBtns);
        left.Controls.Add(new Label
        {
            Text = "알림은 PC 에서 암호화(AES-256-GCM)되어 중계 서버를 거쳐 폰에서만 풀립니다. 서버는 내용을 읽을 수 없습니다.",
            AutoSize = true, MaximumSize = new Size(270, 0), ForeColor = SystemColors.GrayText, Margin = new Padding(3, 8, 3, 3),
        });
        left.Controls.Add(Title("업데이트"));
        left.Controls.Add(_upd);
        var updBtns = new FlowLayoutPanel { AutoSize = true };
        updBtns.Controls.Add(_updCheck); updBtns.Controls.Add(_updGet);
        left.Controls.Add(updBtns);
        _updCheck.Click += async (_, _) => await CheckUpdate(true);
        _updGet.Click += async (_, _) => await GetUpdate();
        _updGet.Visible = false;
        root.Controls.Add(left, 0, 1);

        // ── 오른쪽: 후크 · 규칙 · 테스트
        var right = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, WrapContents = false };
        right.Controls.Add(Title("2. Claude Code 에 연결"));
        right.Controls.Add(_hookState);
        var hookBtns = new FlowLayoutPanel { AutoSize = true };
        hookBtns.Controls.Add(Btn("후크 설치", (_, _) => InstallHook(), primary: true));
        hookBtns.Controls.Add(Btn("후크 제거", (_, _) => RemoveHook()));
        hookBtns.Controls.Add(Btn("settings.json 열기", (_, _) => { if (File.Exists(HookSetup.SettingsPath)) Process.Start("explorer.exe", $"/select,\"{HookSetup.SettingsPath}\""); }));
        right.Controls.Add(hookBtns);

        right.Controls.Add(Title("3. 언제 알릴까요"));
        right.Controls.Add(_all); right.Controls.Add(_each);
        right.Controls.Add(new Label { Text = "질문이 있거나 답을 기다리면 다른 세션이 돌고 있어도 바로 알립니다.", AutoSize = true, ForeColor = SystemColors.GrayText, Margin = new Padding(20, 0, 3, 4) });
        var minRow = new FlowLayoutPanel { AutoSize = true };
        minRow.Controls.Add(new Label { Text = "이보다 짧은 작업은 알리지 않기 (초)", AutoSize = true, Margin = new Padding(3, 6, 3, 3) });
        minRow.Controls.Add(_min);
        right.Controls.Add(minRow);
        right.Controls.Add(_perm); right.Controls.Add(_content);
        var srvRow = new FlowLayoutPanel { AutoSize = true };
        srvRow.Controls.Add(new Label { Text = "중계 서버", AutoSize = true, Margin = new Padding(3, 6, 3, 3) });
        srvRow.Controls.Add(_server);
        right.Controls.Add(srvRow);
        right.Controls.Add(Btn("테스트 알림 보내기", async (s, _) =>
        {
            var b = (Button)s; b.Enabled = false;
            try { string r = await Relay.SendAsync(Program.TestAlert(), _cfg); Log.Write("test  " + r); Toast(r == "보냄" ? "테스트 알림을 보냈습니다." : r); }
            catch (Exception ex) { Log.Write("test  오류 " + ex.Message); Toast("보내지 못했습니다: " + ex.Message); }
            finally { b.Enabled = true; RefreshLog(); }
        }, primary: true));
        root.Controls.Add(right, 1, 1);

        // ── 아래: 기록
        var logBox = new GroupBox { Text = "최근 기록", Dock = DockStyle.Fill, Padding = new Padding(8) };
        logBox.Controls.Add(_log);
        root.Controls.Add(logBox, 0, 2); root.SetColumnSpan(logBox, 2);

        // 값 채우고 바뀌면 저장
        var r = _cfg.Rules;
        _all.Checked = r.Mode != "each"; _each.Checked = r.Mode == "each";
        _perm.Checked = r.PermissionAlerts; _content.Checked = r.IncludeContent; _min.Value = Math.Clamp(r.MinSeconds, 0, 3600);
        _server.Text = _cfg.Server;
        _all.CheckedChanged += (_, _) => SaveRules();
        _perm.CheckedChanged += (_, _) => SaveRules();
        _content.CheckedChanged += (_, _) => SaveRules();
        _min.ValueChanged += (_, _) => SaveRules();
        _server.Leave += (_, _) =>
        {
            string s = _server.Text.Trim().TrimEnd('/');
            if (!Uri.TryCreate(s, UriKind.Absolute, out var u) || (u.Scheme != "https" && u.Scheme != "http")) { _server.Text = _cfg.Server; return; }
            if (s == _cfg.Server) return;
            _cfg.Server = s; _cfg.Save(); DrawQr();
            Toast("서버를 바꿨습니다. 폰에서 QR 을 다시 찍어 주세요.");
        };

        DrawQr(); RefreshHook(); RefreshLog();
        var timer = new System.Windows.Forms.Timer { Interval = 3000 };
        timer.Tick += (_, _) => RefreshLog();
        timer.Start();
        Shown += async (_, _) => { if (Updater.Due()) await CheckUpdate(false); };
    }

    async Task CheckUpdate(bool manual)
    {
        _updCheck.Enabled = false; _upd.ForeColor = SystemColors.ControlText;
        _upd.Text = "확인 중…";
        var r = await Updater.LatestAsync();
        _updCheck.Enabled = true;
        if (r.Error != null)
        {
            _upd.Text = $"지금 버전 {Program.Version}" + (manual ? "\n확인하지 못했습니다: " + r.Error : "");
            return;
        }
        Updater.MarkChecked(r.VerText);
        _rel = r;
        if (r.Newer)
        {
            _upd.ForeColor = Accent;
            _upd.Text = $"새 버전 {r.VerText} 이 나왔습니다 (지금 {Program.Version})" + (r.ExeUrl == null ? "\n릴리스에 실행 파일이 없어 사이트에서 받아 주세요." : "");
            _updGet.Visible = true;
            _updGet.Text = r.ExeUrl != null ? "받아서 설치" : "릴리스 열기";
        }
        else { _upd.Text = $"지금 버전 {Program.Version} · 최신입니다"; _updGet.Visible = false; }
    }

    async Task GetUpdate()
    {
        if (_rel == null) return;
        if (_rel.ExeUrl == null) { Process.Start(new ProcessStartInfo(_rel.Url) { UseShellExecute = true }); return; }
        _updGet.Enabled = _updCheck.Enabled = false;
        try
        {
            string path = await Updater.DownloadAsync(_rel, new Progress<int>(p => _upd.Text = $"새 버전 {_rel.VerText} 받는 중… {p}%"));
            _upd.Text = "설치하는 중… 창이 잠깐 닫혔다가 다시 열립니다.";
            Log.Write($"업데이트 {_rel.VerText} 받음");
            Updater.Launch(path);
            Close();
        }
        catch (Exception ex)
        {
            _upd.Text = "받지 못했습니다: " + ex.Message;
            _updGet.Enabled = _updCheck.Enabled = true;
        }
    }

    void SaveRules()
    {
        _cfg.Rules.Mode = _each.Checked ? "each" : "all";
        _cfg.Rules.PermissionAlerts = _perm.Checked;
        _cfg.Rules.IncludeContent = _content.Checked;
        _cfg.Rules.MinSeconds = (int)_min.Value;
        _cfg.Save();
    }

    void DrawQr()
    {
        using var gen = new QRCodeGenerator();
        using var data = gen.CreateQrCode(_cfg.PairUri, QRCodeGenerator.ECCLevel.M);
        var png = new PngByteQRCode(data).GetGraphic(8);
        _qr.Image?.Dispose();
        _qr.Image = Image.FromStream(new MemoryStream(png));
    }

    void RefreshHook()
    {
        int n = HookSetup.Installed(Program.Marker);
        string cmd = HookSetup.InstalledCommand(Program.Marker);
        bool stale = cmd != null && !cmd.Contains(Program.InstallPath.Replace('\\', '/'), StringComparison.OrdinalIgnoreCase);
        _hookState.ForeColor = n == HookSetup.Events.Length && !stale ? Accent : Color.Firebrick;
        _hookState.Text = n == 0 ? "아직 연결하지 않았습니다. '후크 설치'를 누르세요. (다음에 여는 Claude Code 세션부터 적용)"
            : stale ? "후크가 다른 위치의 ClaNotiNow 를 가리킵니다. '후크 설치'를 다시 누르세요."
            : n < HookSetup.Events.Length ? $"후크 일부만 있습니다 ({n}/{HookSetup.Events.Length}). '후크 설치'를 다시 누르세요."
            : "연결됨: 작업 끝 · 질문 · 권한 확인 후크"
              + (HookSetup.StatusLine(Program.Marker) switch { "ours" => " + 사용량(statusLine)", "other" => " (다른 statusLine 이 있어 사용량 알림은 꺼짐)", _ => " (사용량용 statusLine 없음)" });
        var u = UsageWatch.Last(Config.StateDir);
        _hookState.Text += "\n마지막 사용량: " + (u == null ? "아직 받은 적 없음 (Claude Code 가 statusline 을 실행하면 기록됩니다)"
            : $"{UsageWatch.Line(u)} · {DateTimeOffset.FromUnixTimeSeconds(u.At).ToLocalTime():M/d HH:mm} 기록");
    }

    void InstallHook()
    {
        try
        {
            // 후크가 늘 같은 경로를 가리키도록 설치 위치로 복사 (지금 실행 중인 파일이 그곳이면 그대로)
            string target = Program.InstallPath;
            if (!string.Equals(Path.GetFullPath(Application.ExecutablePath), target, StringComparison.OrdinalIgnoreCase))
            {
                Directory.CreateDirectory(Path.GetDirectoryName(target)!);
                File.Copy(Application.ExecutablePath, target, true);
            }
            string exe = $"\"{target.Replace('\\', '/')}\"";
            string backup = HookSetup.Install(exe + " hook", Program.Marker, exe + " statusline");
            Log.Write("후크 설치 · " + HookSetup.SettingsPath + (backup != null ? " (백업 " + Path.GetFileName(backup) + ")" : ""));
            Toast("설치했습니다. 새로 시작하는 Claude Code 세션부터 알림이 옵니다."
                + (HookSetup.StatusLineInstalled ? "" : "\n\n이미 다른 statusLine 이 있어서 사용량 알림용 statusLine 은 설치하지 않았습니다.")
                + (backup != null ? $"\n\n이전 설정 백업: {backup}" : ""));
        }
        catch (Exception ex) { Toast("설치하지 못했습니다: " + ex.Message); }
        RefreshHook(); RefreshLog();
    }

    void RemoveHook()
    {
        try
        {
            string backup = HookSetup.Uninstall(Program.Marker);
            Log.Write("후크 제거" + (backup != null ? " (백업 " + Path.GetFileName(backup) + ")" : ""));
            Toast("후크를 제거했습니다.");
        }
        catch (Exception ex) { Toast("제거하지 못했습니다: " + ex.Message); }
        RefreshHook(); RefreshLog();
    }

    void RefreshLog()
    {
        var lines = Log.Recent(200).ToArray();
        if (_log.Items.Count == lines.Length && (lines.Length == 0 || (string)_log.Items[0] == lines[0])) return;
        _log.BeginUpdate(); _log.Items.Clear(); _log.Items.AddRange(lines); _log.EndUpdate();
    }

    void Toast(string msg) => MessageBox.Show(this, msg, "ClaNotiNow");

    static Label Title(string t) => new() { Text = t, AutoSize = true, Font = new Font("Malgun Gothic", 11f, FontStyle.Bold), ForeColor = Accent, Margin = new Padding(3, 10, 3, 4) };

    static Button Btn(string text, EventHandler click, bool primary = false)
    {
        var b = new Button { Text = text, AutoSize = true, Padding = new Padding(8, 3, 8, 3), FlatStyle = FlatStyle.System };
        if (primary) b.Font = new Font("Malgun Gothic", 9.5f, FontStyle.Bold);
        if (click != null) b.Click += click;
        return b;
    }
}
