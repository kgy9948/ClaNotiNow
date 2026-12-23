// 처음 설정 마법사 (처음 켤 때 한 번 · 정보 · 업데이트 › '처음 설정 다시')
//   ① 모양(테마) → ② 실행 방식(설치형 · 포터블 · DeckNow) → ③ 알림 규칙 → ④ 폰 연결(QR · 중계 서버) → ⑤ 업데이트 · 실험실 → ⑥ 끝(요약 · 테스트)
//   바꾼 값은 바로 설정(_cfg)에 들어가고 창을 닫을 때 저장. 실행 방식은 '시작하기'를 눌렀을 때만 적용 (건너뛰면 아무것도 설치하지 않음)
//   글은 Windows 표시 언어를 따라 한국어 · 영어. Enter = 다음, Esc = 건너뛰기
using System.Drawing;
using ClaNotiNow.Core;
using QRCoder;

namespace ClaNotiNow;

public sealed class SetupForm : Form
{
    public static readonly bool En = !System.Globalization.CultureInfo.CurrentUICulture.Name.StartsWith("ko", StringComparison.OrdinalIgnoreCase);
    static string T(string ko, string en) => En ? en : ko;
    const int W = 640;

    readonly Config _cfg;
    readonly string _curMode;
    /// <summary>'시작하기'로 끝냄 (건너뛰기 · 닫기가 아님)</summary>
    public bool Finished { get; private set; }
    /// <summary>고른 실행 방식 (Finished 일 때만 적용)</summary>
    public string ModeChoice => _modes.First(o => o.rb.Checked).mode;

    readonly Panel _body = new() { Dock = DockStyle.Fill };
    readonly Panel _top = new() { Dock = DockStyle.Top, Height = 46 };
    readonly Panel _bottom = new() { Dock = DockStyle.Bottom, Height = 60 };
    readonly Label _stepLabel = new() { AutoSize = false, Font = Pal.Small, TextAlign = ContentAlignment.MiddleLeft };
    readonly List<FlowLayoutPanel> _steps = new();
    readonly FlatButton _back, _next, _skip;
    int _i;

    // ① 모양
    Switch _themeAuto; ThemeTile _tileLight, _tileDark;
    // ② 실행 방식
    (string mode, Radio rb)[] _modes;
    // ③ 규칙
    Radio _all, _each; Switch _perm, _content, _usage, _allDone;
    readonly NumericUpDown _min = new() { Minimum = 0, Maximum = 3600, Width = 80, BorderStyle = BorderStyle.FixedSingle };
    // ④ 폰 연결
    readonly PictureBox _qr = new() { SizeMode = PictureBoxSizeMode.Zoom, BackColor = Color.White, Dock = DockStyle.Fill };
    readonly TextBox _server = new() { Width = 320, BorderStyle = BorderStyle.FixedSingle };
    // ⑤ 업데이트
    Switch _upd;
    // ⑥ 끝
    Label _summary, _testResult;

    public SetupForm(Config cfg, string currentMode, bool firstRun)
    {
        _cfg = cfg; _curMode = currentMode;
        var p = Pal.Cur;
        Text = T("ClaNotiNow · 처음 설정", "ClaNotiNow · Setup");
        Font = Pal.Body; BackColor = p.Window; ForeColor = p.Text;
        FormBorderStyle = FormBorderStyle.FixedDialog; MaximizeBox = MinimizeBox = false;
        StartPosition = firstRun ? FormStartPosition.CenterScreen : FormStartPosition.CenterParent;
        ShowInTaskbar = firstRun;
        ClientSize = new Size(W + 64 + SystemInformation.VerticalScrollBarWidth, 680);
        try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

        // 위: 단계 글 + 진행 막대
        _top.BackColor = p.Window;
        _stepLabel.ForeColor = p.SubText; _stepLabel.BackColor = p.Window;
        _stepLabel.SetBounds(28, 10, W, 22);
        _top.Controls.Add(_stepLabel);
        _top.Paint += (_, e) =>
        {
            var g = e.Graphics; g.SmoothingMode = System.Drawing.Drawing2D.SmoothingMode.AntiAlias;
            var track = new RectangleF(28, 36, _top.Width - 56, 4);
            using (var path = Pal.Round(track, 2)) using (var b = new SolidBrush(Color.FromArgb(p.Dark ? 56 : 38, p.Accent))) g.FillPath(b, path);
            var fill = new RectangleF(track.X, track.Y, track.Width * (_i + 1) / Math.Max(1, _steps.Count), track.Height);
            using (var path = Pal.Round(fill, 2)) using (var b = new SolidBrush(p.Accent)) g.FillPath(b, path);
        };

        // 아래: 건너뛰기 · 이전 · 다음/시작하기
        _bottom.BackColor = p.Surface;
        _bottom.Paint += (_, e) => { using var pen = new Pen(p.Border); e.Graphics.DrawLine(pen, 0, 0, _bottom.Width, 0); };
        _skip = new FlatButton(T("건너뛰기", "Skip")) { BackColor = p.Surface };
        _back = new FlatButton(T("이전", "Back")) { BackColor = p.Surface };
        _next = new FlatButton(T("다음", "Next"), FlatButton.Kind.Primary) { BackColor = p.Surface };
        _skip.Click += (_, _) => Close();
        _back.Click += (_, _) => Go(_i - 1);
        _next.Click += (_, _) => { if (_i < _steps.Count - 1) Go(_i + 1); else { Finished = true; Close(); } };
        _bottom.Controls.AddRange(new Control[] { _skip, _back, _next });
        _bottom.Resize += (_, _) => LayoutButtons();
        AcceptButton = _next; CancelButton = _skip;

        Controls.Add(_body); Controls.Add(_bottom); Controls.Add(_top);

        BuildLook(); BuildMode(); BuildRules(); BuildPhone(); BuildMore(); BuildDone();
        Go(0);
    }

    protected override void OnHandleCreated(EventArgs e) { base.OnHandleCreated(e); Pal.DarkTitle(Handle, Pal.Cur.Dark); }

    /// <summary>개발용 화면 캡처: 원하는 단계로</summary>
    public void ShowStep(int i) => Go(i);

    void LayoutButtons()
    {
        int y = (_bottom.Height - _next.Height) / 2;
        _skip.Location = new Point(22, y);
        _next.Width = Math.Max(_next.GetPreferredSize(Size.Empty).Width, 96);
        _next.Location = new Point(_bottom.Width - _next.Width - 22, y);
        _back.Location = new Point(_next.Left - _back.Width - 4, y);
    }

    void Go(int i)
    {
        _i = Math.Clamp(i, 0, _steps.Count - 1);
        NoFlicker.Freeze(this, () =>
        {
            for (int k = 0; k < _steps.Count; k++) _steps[k].Visible = k == _i;
            _steps[_i].BringToFront();
        });
        if (_i == _steps.Count - 1) RefreshSummary();
        _stepLabel.Text = T($"처음 설정 · {_i + 1} / {_steps.Count} 단계", $"Setup · step {_i + 1} of {_steps.Count}");
        _back.Visible = _i > 0;
        _next.Text = _i < _steps.Count - 1 ? T("다음", "Next") : T("시작하기", "Get started");
        _next.Size = _next.GetPreferredSize(Size.Empty);
        LayoutButtons();
        _top.Invalidate();
        _next.Focus();
    }

    FlowLayoutPanel Step(string title, string sub)
    {
        var page = new FlowLayoutPanel
        {
            Dock = DockStyle.Fill, FlowDirection = FlowDirection.TopDown, WrapContents = false, AutoScroll = true,
            Padding = new Padding(28, 14, 28, 10), BackColor = Pal.Cur.Window, Visible = false,
        };
        page.Controls.Add(Ui.Text(title, Pal.Huge, Pal.Cur.Text, new Padding(0, 0, 0, 2)));
        var s = Ui.Sub(sub, new Padding(2, 0, 0, 14)); s.MaximumSize = new Size(W, 0);
        page.Controls.Add(s);
        _body.Controls.Add(page);
        _steps.Add(page);
        return page;
    }

    static Card Card(FlowLayoutPanel page, string title = null, string sub = null) { var c = new Card(title, sub); page.Controls.Add(c); return c; }
    static void Fit(FlowLayoutPanel page) { foreach (Control c in page.Controls) if (c is Card card) card.FitWidth(W); }

    // ① 모양
    void BuildLook()
    {
        var page = Step(T("ClaNotiNow 에 오신 것을 환영합니다", "Welcome to ClaNotiNow"),
            T("Claude Code 가 일을 마치거나 질문하면 폰으로 알려 드립니다. 몇 가지만 고르면 되고, 어느 단계든 건너뛰어도 됩니다 (지금 기본값 그대로).",
              "Your phone gets an alert when Claude Code finishes or asks something. A few quick choices; you can skip any step (the defaults stay as they are)."));
        var c = Card(page, T("창 테마", "Window theme"), T("Now 앱 공통의 심플 라이트 · 심플 다크. '시작하기'를 누르거나 이 창을 닫으면 적용됩니다.",
            "The simple light and dark themes shared by the Now apps. Applied when you press Get started or close this window."));
        _themeAuto = c.Add(new Switch(T("Windows 밝은/어두운 모드 따라가기 (자동)", "Follow Windows light/dark mode (auto)"),
            T("지금 Windows: ", "Windows now: ") + (Pal.SystemDark() ? T("어두움", "dark") : T("밝음", "light"))));
        _tileLight = new ThemeTile(T("심플 라이트", "Simple Light"), T("깔끔한 평면 · 라이트", "Clean, flat · light"), Pal.Light);
        _tileDark = new ThemeTile(T("심플 다크", "Simple Dark"), T("깔끔한 평면 · 다크", "Clean, flat · dark"), Pal.DarkPal);
        c.Add(new Row(_tileLight, _tileDark));
        void Show() { bool d = Pal.For(_cfg.Theme).Dark; _tileLight.Selected = !d; _tileDark.Selected = d; _themeAuto.Checked = _cfg.Theme is not ("dark" or "light"); }
        Show();
        _themeAuto.CheckedChanged += (_, _) =>
        {
            if (_themeAuto.Checked == (_cfg.Theme is not ("dark" or "light"))) return;
            _cfg.Theme = _themeAuto.Checked ? "system" : Pal.For(_cfg.Theme).Dark ? "dark" : "light"; Show();
        };
        _tileLight.Click += (_, _) => { _cfg.Theme = "light"; Show(); };
        _tileDark.Click += (_, _) => { _cfg.Theme = "dark"; Show(); };
        if (En) Card(page).Add(Ui.Sub("This setup follows the Windows display language. The main settings window is in Korean for now; the phone app has a full English UI."));
        Fit(page);
    }

    // ② 실행 방식 (= 시작 방법: 상주 프로그램 없이 Claude Code 가 부를 때만 실행)
    void BuildMode()
    {
        var page = Step(T("실행 방식", "How it runs"),
            T("ClaNotiNow 는 늘 켜져 있지 않고 Claude Code 가 부를 때만 0.5초 실행됩니다. 어디에 둘지 고르세요. '시작하기'를 누르면 고른 방식으로 설치하고 Claude Code 후크를 겁니다 (~/.claude/settings.json 은 바꾸기 전에 백업). 건너뛰면 아무것도 바꾸지 않습니다.",
              "ClaNotiNow does not stay running; Claude Code starts it for half a second when needed. Choose where it lives. Get started installs it that way and adds the Claude Code hooks (~/.claude/settings.json is backed up first). Skipping changes nothing."));
        var card = Card(page);
        _modes = new[]
        {
            (RunMode.Installed, card.Add(new Radio(T("설치형 (권장)", "Installed (recommended)"),
                T("이 PC 에 설치합니다. 시작 메뉴 바로가기가 생기고 '설정 › 앱'에서 지울 수 있습니다. 설정은 사용자 폴더(%APPDATA%)에 둡니다.",
                  "Installs on this PC with a Start menu shortcut; remove it from Settings › Apps. Settings live in your user folder (%APPDATA%).")))),
            (RunMode.Portable, card.Add(new Radio(T("포터블", "Portable"),
                T("설치하지 않고 이 exe 가 있는 폴더에서 씁니다. 설정 · 기록도 같은 폴더에 둡니다. exe 를 옮기면 '후크 설치'를 다시 눌러 주세요.",
                  "No install: runs from the folder this exe is in, with settings and logs next to it. If you move the exe, press Install hooks again.")))),
            (RunMode.DeckNow, card.Add(new Radio(T("DeckNow 플러그인", "DeckNow plugin"),
                T("이 PC 의 DeckNow 가 알림을 보냅니다. 규칙도 DeckNow 앱 › 설정 › 실험실 › 'Claude Code 알림'에서 고릅니다 (DeckNow 가 켜져 있어야 함).",
                  "DeckNow on this PC sends the alerts; rules are set in the DeckNow app › Settings › Labs › Claude Code alerts (DeckNow must be running).")))),
        };
        foreach (var (_, rb) in _modes) rb.Height = 64;
        (_modes.FirstOrDefault(o => o.mode == _curMode).rb ?? _modes[0].rb).Checked = true;
        if (_curMode != null) page.Controls.Add(Ui.Sub(T("지금: ", "Now: ") + ModeName(_curMode) + T(" · 같은 방식이면 아무것도 바꾸지 않습니다.", " · keeping the same one changes nothing."), new Padding(2, 0, 0, 0)));
        Fit(page);
    }

    static string ModeName(string m) => m switch
    {
        RunMode.Installed => T("설치형", "Installed"), RunMode.Portable => T("포터블", "Portable"), RunMode.DeckNow => T("DeckNow 플러그인", "DeckNow plugin"), _ => T("아직 고르지 않음", "not chosen yet"),
    };

    // ③ 알림 규칙 (자주 바꾸는 것)
    void BuildRules()
    {
        var page = Step(T("알림 규칙", "Alert rules"), T("언제 · 무엇을 폰으로 알릴지. 나중에 '알림 규칙' 페이지에서 바꿀 수 있습니다.", "When and what to send to your phone. You can change these later on the Alert rules page."));
        var r = _cfg.Rules;
        var c = Card(page, T("작업이 끝났을 때", "When work finishes"));
        _all = c.Add(new Radio(T("모든 세션이 끝났을 때 한 번", "Once, when all sessions are done"), T("진행 중인 세션이 모두 끝나면 세션별 요약을 묶어서 한 번 보냅니다.", "One alert with a summary per session after the last one finishes.")));
        _each = c.Add(new Radio(T("세션 하나가 끝날 때마다", "Every time a session finishes"), T("세션마다 따로 보냅니다.", "A separate alert for each session.")));
        c.Add(new Row(Ui.Text(T("이보다 짧은 작업은 알리지 않기 (초)", "Skip tasks shorter than (seconds)"), m: new Padding(0, 8, 10, 0)), Ui.Input(_min)));
        c.Add(Ui.Sub(T("질문이 있거나 답을 기다리면 다른 세션이 돌고 있어도 바로 알립니다.", "Questions and waiting-for-answer alerts are always sent right away.")));
        _allDone = c.Add(new Switch(T("모든 작업이 끝나면 정해 둔 글로 알리기", "Use my own text when everything is done"), T("글은 '알림 규칙' 페이지에서 바꿉니다. 지금: ", "Change the text on the Alert rules page. Now: ") + r.AllDoneTitle()));
        var c2 = Card(page, T("그 밖의 알림", "Other alerts"));
        _perm = c2.Add(new Switch(T("권한 확인을 기다릴 때도 알림", "Alert when waiting for permission"), T("명령 실행 허락을 기다릴 때", "When Claude waits for you to allow a command")));
        _usage = c2.Add(new Switch(T("사용량 경고", "Usage warnings"), T("5시간 · 주간 사용량이 80 · 90 · 99 · 100% 를 넘을 때 (터미널 Claude Code 의 statusline 으로 받음)", "When 5-hour or weekly usage passes 80 · 90 · 99 · 100% (from Claude Code's statusline in a terminal)")));
        _content = c2.Add(new Switch(T("요약 · 질문 내용을 알림에 넣기", "Include summaries and questions"), T("끄면 세션 이름과 종류만 보냅니다 (내용은 늘 암호화)", "Off sends only the session name and kind (content is always encrypted)")));
        _all.Checked = r.Mode != "each"; _each.Checked = r.Mode == "each";
        _min.Value = Math.Clamp(r.MinSeconds, 0, 3600);
        _allDone.Checked = r.AllDoneAlert; _allDone.CheckedChanged += (_, _) => r.AllDoneAlert = _allDone.Checked;
        _perm.Checked = r.PermissionAlerts; _usage.Checked = r.UsageAlerts; _content.Checked = r.IncludeContent;
        _all.CheckedChanged += (_, _) => r.Mode = _each.Checked ? "each" : "all";
        _min.ValueChanged += (_, _) => r.MinSeconds = (int)_min.Value;
        _perm.CheckedChanged += (_, _) => r.PermissionAlerts = _perm.Checked;
        _usage.CheckedChanged += (_, _) => r.UsageAlerts = _usage.Checked;
        _content.CheckedChanged += (_, _) => r.IncludeContent = _content.Checked;
        page.Controls.Add(Ui.Sub(T("DeckNow 플러그인으로 쓰면 이 규칙 대신 DeckNow 앱의 규칙을 씁니다.", "With the DeckNow plugin, the rules in the DeckNow app are used instead."), new Padding(2, 0, 0, 0)));
        Fit(page);
    }

    // ④ 폰 연결 (페어링 · 중계 서버)
    void BuildPhone()
    {
        var page = Step(T("폰 연결", "Connect your phone"),
            T("폰에 ClaNotiNow 앱(Android 8.0 이상)을 설치하고 'QR 찍기'로 이 코드를 찍으세요. 나중에 '폰 연결' 페이지에서 해도 됩니다.",
              "Install the ClaNotiNow app on your phone (Android 8.0+) and use Scan QR on this code. You can also do this later on the Connect phone page."));
        var c = Card(page);
        var frame = new Panel { Size = new Size(220, 220), BackColor = Color.White, Margin = new Padding(0, 0, 0, 8), Padding = new Padding(8) };
        frame.Controls.Add(_qr);
        c.Add(frame);
        DrawQr();
        var copy = new FlatButton(T("코드 복사", "Copy code"), glyph: Ui.GCopy);
        copy.Click += (_, _) => { try { Clipboard.SetText(_cfg.PairUri); copy.Text = T("복사했습니다 ✓", "Copied ✓"); copy.Size = copy.GetPreferredSize(Size.Empty); } catch { } };
        var dl = new FlatButton(T("폰 앱 받기", "Get the phone app"), glyph: Ui.GDownload);
        dl.Click += (_, _) => Open(Updater.ReleasesUrl + "/latest");
        c.Add(new Row(copy, dl));
        c.Add(Ui.Sub(T("알림은 이 PC 에서 암호화(AES-256-GCM)되어 폰에서만 풀립니다. 키는 이 QR 에만 들어 있습니다.", "Alerts are encrypted on this PC (AES-256-GCM) and opened only on the phone. The key is only in this QR.")));

        var s = Card(page, T("중계 서버", "Relay server"), T("기본은 공개 ntfy.sh. 직접 운영하는 ntfy 서버로 바꿀 수 있습니다 (바꾸면 QR 이 바뀝니다).", "ntfy.sh by default. You can use your own ntfy server (the QR changes)."));
        s.Add(Ui.Input(_server));
        _server.Text = _cfg.Server;
        _server.Leave += (_, _) => SetServer();
        Fit(page);
    }

    void SetServer()
    {
        string v = _server.Text.Trim().TrimEnd('/');
        if (!Uri.TryCreate(v, UriKind.Absolute, out var u) || (u.Scheme != "https" && u.Scheme != "http")) { _server.Text = _cfg.Server; return; }
        if (v == _cfg.Server) return;
        _cfg.Server = v; DrawQr();
    }

    void DrawQr()
    {
        using var gen = new QRCodeGenerator();
        using var data = gen.CreateQrCode(_cfg.PairUri, QRCodeGenerator.ECCLevel.M);
        var png = new PngByteQRCode(data).GetGraphic(8);
        _qr.Image?.Dispose();
        _qr.Image = Image.FromStream(new MemoryStream(png));
    }

    // ⑤ 업데이트 · 실험실
    void BuildMore()
    {
        var page = Step(T("업데이트 · 실험실", "Updates · Labs"), T("새 버전 확인과 실험 기능 안내.", "New-version checks and the experimental features."));
        var c = Card(page, T("업데이트", "Updates"));
        _upd = c.Add(new Switch(T("하루 한 번 자동으로 확인", "Check once a day"), T("창을 열 때 새 버전이 있는지 보고, 있으면 받아서 설치할 수 있습니다", "When the window opens; you can download and install from there")));
        _upd.Checked = !_cfg.NoAutoUpdate;
        _upd.CheckedChanged += (_, _) => _cfg.NoAutoUpdate = !_upd.Checked;

        var l = Card(page, "🧪 " + T("실험실 (폰 앱)", "Labs (phone app)"));
        var warn = l.Add(Ui.Text("⚠ " + T("실험 기능은 불안정하거나 예고 없이 바뀌거나 빠질 수 있습니다. 문제가 생기면 끄세요.",
            "Experimental features may be unstable, and may change or disappear without notice. Turn them off if something goes wrong."), Pal.Body, Pal.Cur.Warn));
        warn.Margin = new Padding(0, 0, 0, 6);
        l.Add(Ui.Sub(T("실험 기능은 폰 앱 › 설정 맨 아래 '실험실'에 있고 모두 기본 꺼짐입니다: 알림 소리 내어 읽기 · 대기 표시에 사용량 · 답 안 한 질문 다시 알리기 · 오래된 알림 자동 지우기 · 잠금 화면에서 내용 숨기기 · 답한 질문 알림 치우기, ⚙ 질문은 방해 금지 모드도 뚫기 · 모바일 데이터 항상 켜 두기.",
            "Labs are at the bottom of the phone app's Settings, all off by default: read alerts aloud, usage in the waiting indicator, remind unanswered questions, auto-delete old alerts, hide content on the lock screen, clear answered questions, ⚙ questions break through Do Not Disturb, keep mobile data always on.")));
        l.Add(Ui.Sub(T("⚙ 표시는 폰의 시스템 설정 · 권한을 바꾸므로 켤 때 무엇을 바꾸는지 보여 주는 경고 창을 거치고, '모두 되돌리기'로 원래대로 돌릴 수 있습니다. 폰 앱의 처음 설정에서도 켤 수 있습니다.",
            "⚙ labs change a phone system setting or permission, so they show a warning with what changes before turning on, and Revert all puts everything back. You can also turn them on in the phone app's setup.")));
        Fit(page);
    }

    // ⑥ 끝
    void BuildDone()
    {
        var page = Step(T("준비 끝", "All set"), T("모두 언제든 바꿀 수 있습니다. 이 안내는 '정보 · 업데이트 › 처음 설정 다시'로 다시 열 수 있습니다.",
            "You can change all of this any time. Open this guide again from About · Updates › Run setup again."));
        var c = Card(page, T("고른 것", "Your choices"));
        _summary = c.Add(Ui.Text("", Pal.Body));
        var t = Card(page, T("테스트", "Test"), T("폰을 연결했다면 테스트 알림으로 확인해 보세요. (후크는 '시작하기'를 누른 뒤 새로 여는 Claude Code 세션부터 적용됩니다)",
            "If your phone is connected, try a test alert. (Hooks apply to Claude Code sessions started after Get started.)"));
        var send = new FlatButton(T("테스트 알림 보내기", "Send a test alert"), FlatButton.Kind.Primary, Ui.GSend);
        _testResult = Ui.Sub("");
        send.Click += async (_, _) =>
        {
            send.Enabled = false; _testResult.Text = T("보내는 중…", "Sending…");
            try { string r = await Relay.SendAsync(Program.TestAlert(), _cfg); Log.Write("test  " + r + " (처음 설정)"); _testResult.Text = r == "보냄" ? T("보냈습니다. 폰에 곧 도착합니다.", "Sent. It should arrive on the phone shortly.") : r; }
            catch (Exception ex) { _testResult.Text = T("보내지 못했습니다: ", "Could not send: ") + ex.Message; }
            finally { send.Enabled = true; }
        };
        t.Add(new Row(send));
        t.Add(_testResult);
        Fit(page);
    }

    void RefreshSummary()
    {
        SetServer();
        var r = _cfg.Rules;
        string on(bool b) => b ? T("켬", "on") : T("끔", "off");
        string mode = ModeChoice;
        var lines = new List<string>
        {
            T("테마: ", "Theme: ") + (_cfg.Theme switch { "dark" => T("심플 다크", "Simple Dark"), "light" => T("심플 라이트", "Simple Light"), _ => T("자동 (Windows 따라가기)", "Auto (follow Windows)") }),
            T("실행 방식: ", "Runs as: ") + ModeName(mode) + (mode == _curMode ? T(" (그대로)", " (unchanged)") : T(" · '시작하기'를 누르면 적용", " · applied when you press Get started")),
            T("작업 끝 알림: ", "Finish alerts: ") + (r.Mode == "each" ? T("세션마다", "every session") : T("모든 세션이 끝났을 때 한 번", "once when all are done")) + T($" · {r.MinSeconds}초보다 짧은 작업은 빼기", $" · skip tasks under {r.MinSeconds}s"),
            T("권한 확인 알림: ", "Permission alerts: ") + on(r.PermissionAlerts) + T(" · 사용량 경고: ", " · usage warnings: ") + on(r.UsageAlerts) + T(" · 내용 넣기: ", " · include content: ") + on(r.IncludeContent),
            T("중계 서버: ", "Relay: ") + _cfg.Server,
            T("자동 업데이트 확인: ", "Daily update check: ") + on(!_cfg.NoAutoUpdate),
        };
        _summary.Text = "• " + string.Join("\n• ", lines);
        _summary.MaximumSize = new Size(W - 40, 0);
    }

    protected override void OnFormClosing(FormClosingEventArgs e) { SetServer(); base.OnFormClosing(e); }

    static void Open(string url) { try { System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(url) { UseShellExecute = true }); } catch { } }
}
