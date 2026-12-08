// 실행 방식 고르기: 설치형 · 포터블 · DeckNow 플러그인 (처음 실행할 때, 그리고 '실행 방식 바꾸기')
using System.Drawing;

namespace ClaNotiNow;

public sealed class ModeForm : Form
{
    public string Choice { get; private set; }

    readonly (string mode, RadioButton rb)[] _opts;

    public ModeForm(string current, bool firstRun)
    {
        Text = "ClaNotiNow · 실행 방식";
        Font = new Font("Malgun Gothic", 9.5f);
        FormBorderStyle = FormBorderStyle.FixedDialog; MaximizeBox = MinimizeBox = false;
        StartPosition = FormStartPosition.CenterParent; AutoSize = true; AutoSizeMode = AutoSizeMode.GrowAndShrink;
        ShowInTaskbar = firstRun;
        try { Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath); } catch { }

        var col = new FlowLayoutPanel { FlowDirection = FlowDirection.TopDown, AutoSize = true, WrapContents = false, Padding = new Padding(16), Dock = DockStyle.Fill };
        Controls.Add(col);
        col.Controls.Add(new Label
        {
            Text = firstRun ? "ClaNotiNow 를 어떻게 쓸까요? 나중에 창에서 '실행 방식 바꾸기'로 바꿀 수 있습니다."
                            : "실행 방식을 고르세요. 폰 연결(페어링 키)은 그대로 옮겨집니다.",
            AutoSize = true, MaximumSize = new Size(520, 0), Margin = new Padding(0, 0, 0, 8),
        });

        _opts = new[]
        {
            (RunMode.Installed, Option(col, "설치형 (권장)",
                "이 PC 에 설치합니다. 시작 메뉴에 바로가기가 생기고 '설정 › 앱'에서 지울 수 있습니다. 설정은 사용자 폴더(%APPDATA%)에 둡니다.")),
            (RunMode.Portable, Option(col, "포터블",
                "설치하지 않고 이 exe 가 있는 폴더에서 씁니다. 설정 · 기록도 같은 폴더에 둡니다. exe 를 다른 곳으로 옮기면 '후크 설치'를 다시 눌러 주세요.")),
            (RunMode.DeckNow, Option(col, "DeckNow 플러그인",
                "이 PC 의 DeckNow 가 알림을 보냅니다. DeckNow 앱 › 설정 › 실험실 › 'Claude Code 알림'을 켜 두세요. 알림은 ClaNotiNow 폰 앱 대신 DeckNow 앱에 뜨고, 알림 규칙도 DeckNow 앱에서 고릅니다.")),
        };
        var sel = _opts.FirstOrDefault(o => o.mode == current).rb ?? _opts[0].rb;
        sel.Checked = true;

        var btns = new FlowLayoutPanel { AutoSize = true, FlowDirection = FlowDirection.RightToLeft, Width = 520, Margin = new Padding(0, 10, 0, 0) };
        var ok = new Button { Text = firstRun ? "시작하기" : "적용", AutoSize = true, Padding = new Padding(10, 3, 10, 3), DialogResult = DialogResult.OK, Font = new Font(Font, FontStyle.Bold) };
        ok.Click += (_, _) => Choice = _opts.First(o => o.rb.Checked).mode;
        btns.Controls.Add(ok);
        if (!firstRun) btns.Controls.Add(new Button { Text = "취소", AutoSize = true, Padding = new Padding(10, 3, 10, 3), DialogResult = DialogResult.Cancel });
        col.Controls.Add(btns);
        AcceptButton = ok;
    }

    static RadioButton Option(Control parent, string title, string desc)
    {
        var rb = new RadioButton { Text = title, AutoSize = true, Font = new Font("Malgun Gothic", 10.5f, FontStyle.Bold), Margin = new Padding(3, 8, 3, 0) };
        parent.Controls.Add(rb);
        var d = new Label { Text = desc, AutoSize = true, MaximumSize = new Size(500, 0), ForeColor = SystemColors.GrayText, Margin = new Padding(22, 0, 3, 4) };
        d.Click += (_, _) => rb.Checked = true;
        parent.Controls.Add(d);
        return rb;
    }
}
