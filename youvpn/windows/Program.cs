using System.Diagnostics;
using System.Text.Json;

namespace YouVPN;

record Server(string Name, string Conf);

static class Program
{
    [STAThread]
    static void Main()
    {
        ApplicationConfiguration.Initialize();
        Application.Run(new MainForm());
    }
}

class MainForm : Form
{
    const string Tun = "youvpn";
    static readonly string[] WgPaths =
    {
        @"C:\Program Files\WireGuard\wireguard.exe",
        @"C:\Program Files (x86)\WireGuard\wireguard.exe",
    };
    static readonly string DataDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData), "YouVPN");
    static readonly string ListFile = Path.Combine(DataDir, "servers.json");
    static readonly string ConfDir = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.CommonApplicationData), "YouVPN");

    List<Server> servers = new();
    readonly ListBox lb = new();
    readonly Label status = new();
    readonly Button btn = new();
    readonly System.Windows.Forms.Timer timer = new() { Interval = 2000 };

    static readonly Color Bg = Color.FromArgb(14, 17, 22), Card = Color.FromArgb(26, 31, 41),
        Acc = Color.FromArgb(124, 92, 255), Ok = Color.FromArgb(46, 204, 113), Dim = Color.FromArgb(139, 147, 163);

    public MainForm()
    {
        Text = "You VPN";
        Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
        ClientSize = new Size(420, 560);
        FormBorderStyle = FormBorderStyle.FixedSingle;
        MaximizeBox = false;
        StartPosition = FormStartPosition.CenterScreen;
        BackColor = Bg; ForeColor = Color.White;
        Font = new Font("Segoe UI", 10f);

        var title = new Label { Text = "You VPN", Font = new Font("Segoe UI", 22f, FontStyle.Bold), Left = 20, Top = 16, AutoSize = true };
        status.Left = 22; status.Top = 66; status.AutoSize = true;

        btn.SetBounds(20, 100, 380, 56);
        btn.FlatStyle = FlatStyle.Flat; btn.FlatAppearance.BorderSize = 0;
        btn.Font = new Font("Segoe UI", 13f, FontStyle.Bold); btn.ForeColor = Color.White;
        btn.Click += (_, _) => Toggle();

        var h = new Label { Text = "Серверы", Font = new Font("Segoe UI", 12f, FontStyle.Bold), Left = 20, Top = 176, AutoSize = true };

        lb.SetBounds(20, 208, 380, 240);
        lb.BackColor = Card; lb.ForeColor = Color.White; lb.BorderStyle = BorderStyle.None;
        lb.Font = new Font("Segoe UI", 12f); lb.ItemHeight = 30; lb.DrawMode = DrawMode.OwnerDrawFixed;
        lb.DrawItem += (s, e) =>
        {
            if (e.Index < 0) return;
            bool sel = (e.State & DrawItemState.Selected) != 0;
            using var br = new SolidBrush(sel ? Color.FromArgb(42, 36, 80) : Card);
            e.Graphics.FillRectangle(br, e.Bounds);
            TextRenderer.DrawText(e.Graphics, (sel ? "✓  " : "    ") + lb.Items[e.Index], lb.Font,
                new Point(e.Bounds.X + 8, e.Bounds.Y + 3), Color.White);
        };
        lb.SelectedIndexChanged += (_, _) => SaveList();

        var bFile = Mk("Из файла .conf", 20, 464, 185, 44); bFile.Click += (_, _) => FromFile();
        var bPaste = Mk("Вставить текст", 215, 464, 185, 44); bPaste.Click += (_, _) => Paste();
        var bDel = Mk("Удалить выбранный", 20, 514, 380, 36); bDel.Click += (_, _) => Delete();

        Controls.AddRange(new Control[] { title, status, btn, h, lb, bFile, bPaste, bDel });

        Load += (_, _) => { LoadList(); Refresh2(); EnsureWireGuard(); };
        timer.Tick += (_, _) => Refresh2();
        timer.Start();
    }

    Button Mk(string t, int x, int y, int w, int hh)
    {
        var b = new Button { Text = t, FlatStyle = FlatStyle.Flat, BackColor = Card, ForeColor = Color.White };
        b.FlatAppearance.BorderSize = 0; b.SetBounds(x, y, w, hh);
        return b;
    }

    static string Wg() => WgPaths.FirstOrDefault(File.Exists);

    void EnsureWireGuard()
    {
        if (Wg() != null) return;
        var r = MessageBox.Show(
            "Для работы нужен официальный WireGuard (бесплатный, wireguard.com).\n\nСкачать и установить его сейчас?",
            "You VPN", MessageBoxButtons.YesNo, MessageBoxIcon.Question);
        if (r != DialogResult.Yes) return;
        try
        {
            string tmp = Path.Combine(Path.GetTempPath(), "wireguard-installer.exe");
            using (var http = new HttpClient())
            {
                var data = http.GetByteArrayAsync("https://download.wireguard.com/windows-client/wireguard-installer.exe").Result;
                File.WriteAllBytes(tmp, data);
            }
            Process.Start(new ProcessStartInfo(tmp) { UseShellExecute = true })?.WaitForExit();
        }
        catch (Exception ex)
        {
            MessageBox.Show("Не удалось скачать: " + ex.Message + "\nУстановите WireGuard вручную с wireguard.com/install");
        }
    }

    static (int code, string output) Run(string exe, string args)
    {
        var p = Process.Start(new ProcessStartInfo(exe, args)
        {
            UseShellExecute = false, CreateNoWindow = true,
            RedirectStandardOutput = true, RedirectStandardError = true,
        });
        string o = p.StandardOutput.ReadToEnd() + p.StandardError.ReadToEnd();
        p.WaitForExit();
        return (p.ExitCode, o);
    }

    static bool IsUp()
    {
        try
        {
            var (_, o) = Run("sc.exe", "query WireGuardTunnel$" + Tun);
            return o.Contains("RUNNING");
        }
        catch { return false; }
    }

    void Refresh2()
    {
        bool up = IsUp();
        status.Text = up ? "● Подключено" : "○ Не подключено";
        status.ForeColor = up ? Ok : Dim;
        btn.Text = up ? "Отключить" : "Подключить";
        btn.BackColor = up ? Color.FromArgb(192, 57, 43) : Acc;
        btn.Enabled = servers.Count > 0 || up;
        lb.Enabled = !up;
    }

    void Toggle()
    {
        btn.Enabled = false; status.Text = "…";
        Application.DoEvents();
        try
        {
            string wg = Wg();
            if (wg == null) { EnsureWireGuard(); wg = Wg(); if (wg == null) return; }
            if (IsUp())
            {
                Run(wg, "/uninstalltunnelservice " + Tun);
            }
            else
            {
                if (lb.SelectedIndex < 0) { MessageBox.Show("Выберите сервер"); return; }
                Directory.CreateDirectory(ConfDir);
                string path = Path.Combine(ConfDir, Tun + ".conf");
                File.WriteAllText(path, servers[lb.SelectedIndex].Conf);
                var (code, o) = Run(wg, "/installtunnelservice \"" + path + "\"");
                if (code != 0) MessageBox.Show("Ошибка запуска туннеля:\n" + o);
                Thread.Sleep(1500);
            }
        }
        catch (Exception ex) { MessageBox.Show(ex.Message); }
        Refresh2();
    }

    void LoadList()
    {
        try
        {
            if (File.Exists(ListFile))
            {
                var d = JsonSerializer.Deserialize<Saved>(File.ReadAllText(ListFile));
                servers = d.Servers ?? new();
                foreach (var s in servers) lb.Items.Add(s.Name);
                if (servers.Count > 0) lb.SelectedIndex = Math.Clamp(d.Selected, 0, servers.Count - 1);
            }
        }
        catch { }
    }

    class Saved { public List<Server> Servers { get; set; } public int Selected { get; set; } }

    void SaveList()
    {
        try
        {
            Directory.CreateDirectory(DataDir);
            File.WriteAllText(ListFile, JsonSerializer.Serialize(new Saved { Servers = servers, Selected = lb.SelectedIndex }));
        }
        catch { }
    }

    bool Add(string name, string conf)
    {
        if (!conf.Contains("[Interface]") || !conf.Contains("[Peer]"))
        {
            MessageBox.Show("Это не похоже на WireGuard-конфиг (нужны секции [Interface] и [Peer]).");
            return false;
        }
        if (string.IsNullOrWhiteSpace(name)) name = "Сервер " + (servers.Count + 1);
        servers.Add(new Server(name.Trim(), conf));
        lb.Items.Add(name.Trim());
        lb.SelectedIndex = lb.Items.Count - 1;
        SaveList(); Refresh2();
        return true;
    }

    void FromFile()
    {
        using var d = new OpenFileDialog { Filter = "WireGuard config (*.conf)|*.conf|Все файлы|*.*" };
        if (d.ShowDialog() != DialogResult.OK) return;
        Add(Path.GetFileNameWithoutExtension(d.FileName), File.ReadAllText(d.FileName));
    }

    void Paste()
    {
        using var f = new Form
        {
            Text = "Добавить конфиг", ClientSize = new Size(440, 380), StartPosition = FormStartPosition.CenterParent,
            BackColor = Bg, ForeColor = Color.White, FormBorderStyle = FormBorderStyle.FixedDialog, MaximizeBox = false, MinimizeBox = false,
        };
        var n = new TextBox { Left = 15, Top = 15, Width = 410, PlaceholderText = "Название сервера" };
        var t = new TextBox { Left = 15, Top = 50, Width = 410, Height = 270, Multiline = true, AcceptsReturn = true, ScrollBars = ScrollBars.Vertical, Font = new Font("Consolas", 10f) };
        var ok = new Button { Text = "Добавить", Left = 15, Top = 330, Width = 410, Height = 36, DialogResult = DialogResult.OK, FlatStyle = FlatStyle.Flat, BackColor = Acc };
        f.Controls.AddRange(new Control[] { n, t, ok });
        f.AcceptButton = null;
        if (f.ShowDialog(this) == DialogResult.OK) Add(n.Text, t.Text);
    }

    void Delete()
    {
        int i = lb.SelectedIndex;
        if (i < 0 || IsUp()) return;
        servers.RemoveAt(i); lb.Items.RemoveAt(i);
        if (lb.Items.Count > 0) lb.SelectedIndex = 0;
        SaveList(); Refresh2();
    }
}
