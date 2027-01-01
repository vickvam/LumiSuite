// LumiWeb: a small window around Windows' own WebView2, apart from the Lumi apps.
//   masuk <profil> <judul> <alamat> <ikon|-> <gelap|terang>   shows Google's own sign-in page; once YouTube says you're in, the session's cookies are written to the app that asked
//   segarkan <profil>                                           the same without a window, for a session that's there already
//   hitung <profil> <kode.js>...                                runs the player's code for the app: no page, no network
//   putar <profil> <nama> <jendela>                             YouTube's own player inside the window of the app, which says where over its input: "buka <berkas>", "di <x> <y> <lebar> <tinggi>", "sembunyi", "js <kode>"
// What is typed on the page is never read.
using System;
using System.Collections.Generic;
using System.Drawing;
using System.IO;
using System.Linq;
using System.Runtime.InteropServices;
using System.Text;
using System.Threading;
using System.Threading.Tasks;
using System.Windows.Forms;
using Microsoft.Web.WebView2.Core;
using Microsoft.Web.WebView2.WinForms;

static class Program {
    static readonly TextWriter Out = new StreamWriter(Console.OpenStandardOutput(), new UTF8Encoding(false)) { AutoFlush = true };

    [STAThread] static int Main(string[] a) {
        Application.EnableVisualStyles();
        try {
            if (a.Length > 5 && a[0] == "masuk") Application.Run(new SignIn(a[1], a[2], a[3], a[4], a[5] == "gelap"));
            else if (a.Length > 1 && a[0] == "segarkan") Application.Run(new Renew(a[1]));
            else if (a.Length > 2 && a[0] == "hitung") Application.Run(new Counter(a[1], a.Skip(2).ToArray()));
            else if (a.Length > 3 && a[0] == "putar") Application.Run(new Player(a[1], a[2], new IntPtr(long.Parse(a[3]))));
            else return 2;
        } catch (WebView2RuntimeNotFoundException) { Error("WebView2 dari Microsoft belum terpasang. Pasang dari https://go.microsoft.com/fwlink/p/?LinkId=2124703 lalu coba lagi"); return 3; }
        catch (Exception e) { Error(e.Message); return 1; }
        return 0;
    }

    public static void Say(string s) { Out.WriteLine(s); }
    public static void Error(string s) { Say("{\"error\":" + Quote(s) + "}"); }
    public static string Quote(string s) {
        var b = new StringBuilder("\"");
        foreach (var c in s) if (c == '"' || c == '\\') b.Append('\\').Append(c); else if (c < 32) b.AppendFormat("\\u{0:x4}", (int)c); else b.Append(c);
        return b.Append('"').ToString();
    }

    public static async Task<CoreWebView2Environment> Env(string dir, string args = null) {
        Directory.CreateDirectory(dir);
        return await CoreWebView2Environment.CreateAsync(null, dir, new CoreWebView2EnvironmentOptions(args, "id"));
    }

    /** The session's cookies as a browser sends them, or null when nobody is signed in. */
    public static async Task<string> Session(CoreWebView2 w) {
        var all = await w.CookieManager.GetCookiesAsync("https://www.youtube.com");
        var names = new HashSet<string>(all.Select(c => c.Name));
        if (!(names.Contains("SAPISID") || names.Contains("__Secure-3PAPISID")) || !names.Contains("LOGIN_INFO")) return null;
        return string.Join("; ", all.Select(c => c.Name + "=" + c.Value));
    }
    public static bool OnYouTube(string url) { Uri u; return Uri.TryCreate(url, UriKind.Absolute, out u) && u.Scheme == "https" && (u.Host == "youtube.com" || u.Host.EndsWith(".youtube.com")); }
}

/** A bare window inside that of another program. */
class Inside : Control {
    [DllImport("user32.dll")] static extern bool SetWindowPos(IntPtr h, IntPtr after, int x, int y, int w, int t, uint how);
    readonly IntPtr over;
    public Inside(IntPtr over) { this.over = over; BackColor = Color.Black; }
    protected override CreateParams CreateParams { get { var p = base.CreateParams; p.Parent = over; p.Style = unchecked((int)0x46000000); p.ExStyle = 0; return p; } }
    public void Place(int x, int y, int w, int t) { SetWindowPos(Handle, IntPtr.Zero, x, y, w, t, 0x0010 | 0x0040); }
    public void Conceal() { SetWindowPos(Handle, IntPtr.Zero, 0, 0, 0, 0, 0x0001 | 0x0002 | 0x0004 | 0x0010 | 0x0080); }
}

/** YouTube's own player, as YouTube offers it to other apps: it knows the app by its name, keeps its buttons, and nothing lies over it. */
class Player : ApplicationContext {
    readonly Inside pane; readonly WebView2 web = new WebView2 { Dock = DockStyle.Fill, DefaultBackgroundColor = Color.Black };
    string page = ""; int turn;

    public Player(string dir, string host, IntPtr over) {
        pane = new Inside(over); pane.CreateControl(); var made = pane.Handle;
        pane.Controls.Add(web);
        var home = "https://" + host + "/";
        pane.BeginInvoke(new Action(async () => {
            try {
                await web.EnsureCoreWebView2Async(await Program.Env(dir, "--autoplay-policy=no-user-gesture-required"));
                var w = web.CoreWebView2;
                w.Settings.AreDevToolsEnabled = false; w.Settings.IsStatusBarEnabled = false; w.Settings.AreDefaultContextMenusEnabled = false; w.Settings.IsPasswordAutosaveEnabled = false; w.Settings.IsGeneralAutofillEnabled = false;
                w.AddWebResourceRequestedFilter(home + "*", CoreWebView2WebResourceContext.All);
                w.WebResourceRequested += (x, y) => { if (y.Request.Uri.StartsWith(home)) y.Response = w.Environment.CreateWebResourceResponse(new MemoryStream(Encoding.UTF8.GetBytes(page)), 200, "OK", "Content-Type: text/html; charset=utf-8\r\nReferrer-Policy: strict-origin-when-cross-origin"); };
                w.WebMessageReceived += (x, y) => { if (y.Source.StartsWith(home)) try { Program.Say(y.TryGetWebMessageAsString().Replace("\r", " ").Replace("\n", " ")); } catch (ArgumentException) { } };
                w.ContainsFullScreenElementChanged += (x, y) => Program.Say("{\"t\":\"penuh\",\"on\":" + (w.ContainsFullScreenElement ? "true" : "false") + "}");
                w.NewWindowRequested += (x, y) => { y.Handled = true; if (y.IsUserInitiated) Outside(y.Uri); };
                w.NavigationStarting += (x, y) => { if (!y.Uri.StartsWith(home) && y.Uri != "about:blank") { y.Cancel = true; if (y.IsUserInitiated) Outside(y.Uri); } };
                w.ProcessFailed += (x, y) => { if (y.ProcessFailedKind == CoreWebView2ProcessFailedKind.BrowserProcessExited || y.ProcessFailedKind == CoreWebView2ProcessFailedKind.RenderProcessExited) { Program.Say("{\"t\":\"galat\",\"code\":-2}"); ExitThread(); } };
                Program.Say("{\"t\":\"buka\"}");
                var t = new Thread(() => {
                    string line;
                    while ((line = Console.In.ReadLine()) != null) { var s = line; try { pane.BeginInvoke(new Action(() => Do(w, home, s))); } catch (InvalidOperationException) { break; } }
                    Environment.Exit(0);
                }) { IsBackground = true };
                t.Start();
            } catch (WebView2RuntimeNotFoundException) { Program.Say("{\"t\":\"galat\",\"code\":-3}"); ExitThread(); }
            catch (Exception x) { Program.Error(x.Message); Program.Say("{\"t\":\"galat\",\"code\":-2}"); ExitThread(); }
        }));
    }

    static void Outside(string url) { if (Program.OnYouTube(url)) try { System.Diagnostics.Process.Start(new System.Diagnostics.ProcessStartInfo(url) { UseShellExecute = true }); } catch (Exception) { } }

    async void Do(CoreWebView2 w, string home, string s) {
        try {
            if (s.StartsWith("buka ")) { page = File.ReadAllText(s.Substring(5)); w.Navigate(home + "?" + ++turn); }
            else if (s.StartsWith("di ")) { var n = s.Split(' '); pane.Place(int.Parse(n[1]), int.Parse(n[2]), int.Parse(n[3]), int.Parse(n[4])); }
            else if (s == "sembunyi") pane.Conceal();
            else if (s == "kosong") { pane.Conceal(); w.Navigate("about:blank"); }
            else if (s.StartsWith("js ")) await w.ExecuteScriptAsync(s.Substring(3));
        } catch (Exception x) { Program.Error(x.Message); }
    }
}

class SignIn : Form {
    [DllImport("dwmapi.dll")] static extern int DwmSetWindowAttribute(IntPtr h, int what, ref int v, int size);
    readonly WebView2 web = new WebView2 { Dock = DockStyle.Fill };
    readonly Label where = new Label { Dock = DockStyle.Top, Height = 30, TextAlign = ContentAlignment.MiddleLeft, Padding = new Padding(14, 0, 14, 0), Text = "Menyiapkan…" };
    bool done;

    public SignIn(string dir, string title, string url, string icon, bool dark) {
        Text = title; Width = 540; Height = 760; MinimumSize = new Size(420, 520); StartPosition = FormStartPosition.CenterScreen;
        if (File.Exists(icon)) Icon = new Icon(icon);
        // the colors of the water, as in the app
        BackColor = dark ? Color.FromArgb(0x07, 0x22, 0x5A) : Color.FromArgb(0xDD, 0xF2, 0xFF);
        where.BackColor = BackColor; where.ForeColor = dark ? Color.FromArgb(0xA6, 0xC1, 0xE4) : Color.FromArgb(0x45, 0x62, 0x87); where.Font = new Font("Segoe UI", 9f);
        web.DefaultBackgroundColor = BackColor;
        Controls.Add(web); Controls.Add(where);
        HandleCreated += (s, e) => { int on = dark ? 1 : 0; DwmSetWindowAttribute(Handle, 20, ref on, 4); int c = ColorTranslator.ToWin32(dark ? Color.FromArgb(0x0B, 0x3C, 0x8C) : Color.FromArgb(0xA9, 0xE0, 0xFF)); DwmSetWindowAttribute(Handle, 35, ref c, 4); };
        Shown += async (s, e) => {
            Activate();
            try {
                await web.EnsureCoreWebView2Async(await Program.Env(dir));
                var w = web.CoreWebView2;
                w.Settings.AreDevToolsEnabled = false; w.Settings.IsStatusBarEnabled = false; w.Settings.IsPasswordAutosaveEnabled = false; w.Settings.IsGeneralAutofillEnabled = false;
                w.SourceChanged += (x, y) => { Uri u; where.Text = Uri.TryCreate(w.Source, UriKind.Absolute, out u) ? u.Host : ""; };
                w.NewWindowRequested += (x, y) => { y.Handled = true; w.Navigate(y.Uri); };
                w.NavigationCompleted += async (x, y) => {
                    if (done || !Program.OnYouTube(w.Source)) return;
                    var c = await Program.Session(w);
                    if (c == null || done) return;
                    done = true; Program.Say("{\"cookies\":" + Program.Quote(c) + "}"); Close();
                };
                w.Navigate(url);
            } catch (WebView2RuntimeNotFoundException) { Program.Error("WebView2 dari Microsoft belum terpasang. Pasang dari https://go.microsoft.com/fwlink/p/?LinkId=2124703 lalu coba lagi"); Close(); }
            catch (Exception x) { Program.Error("Halaman masuk tidak bisa dibuka: " + x.Message); Close(); }
        };
    }
}

/** A form nobody sees, as WebView2 needs a window. */
class Hidden : Form {
    protected readonly WebView2 web = new WebView2 { Width = 400, Height = 300 };
    public Hidden() { ShowInTaskbar = false; FormBorderStyle = FormBorderStyle.None; StartPosition = FormStartPosition.Manual; Location = new Point(-32000, -32000); Size = new Size(400, 300); Controls.Add(web); }
    protected override bool ShowWithoutActivation { get { return true; } }
    protected override CreateParams CreateParams { get { var p = base.CreateParams; p.ExStyle |= 0x80 | 0x08000000; return p; } }
}

class Renew : Hidden {
    public Renew(string dir) {
        Shown += async (s, e) => {
            try {
                await web.EnsureCoreWebView2Async(await Program.Env(dir, "--mute-audio"));
                var w = web.CoreWebView2;
                w.NavigationCompleted += async (x, y) => { var c = Program.OnYouTube(w.Source) ? await Program.Session(w) : null; Program.Say(c == null ? "{}" : "{\"cookies\":" + Program.Quote(c) + "}"); Close(); };
                // small, and enough for Google to renew the session
                w.Navigate("https://www.youtube.com/account");
            } catch (Exception x) { Program.Error(x.Message); Close(); }
        };
    }
}

class Counter : Hidden {
    public Counter(string dir, string[] codes) {
        Shown += async (s, e) => {
            try {
                await web.EnsureCoreWebView2Async(await Program.Env(dir, "--disable-background-networking"));
                var w = web.CoreWebView2;
                w.AddWebResourceRequestedFilter("*", CoreWebView2WebResourceContext.All);
                w.WebResourceRequested += (x, y) => { y.Response = w.Environment.CreateWebResourceResponse(null, 403, "Tidak", ""); };
                foreach (var c in codes) await w.ExecuteScriptAsync(File.ReadAllText(c));
                var t = new Thread(() => {
                    string line;
                    while ((line = Console.In.ReadLine()) != null) {
                        var f = line.Trim(); if (f.Length == 0) continue;
                        var said = new ManualResetEventSlim();
                        BeginInvoke(new Action(async () => {
                            try {
                                var r = await w.ExecuteScriptAsync("(function(){try{return JSON.stringify(jsc.default(" + File.ReadAllText(f) + "))}catch(e){return JSON.stringify({error:String(e&&e.stack||e)})}})()");
                                File.WriteAllText(f + ".jawab", Unquote(r), new UTF8Encoding(false)); Program.Say("siap");
                            } catch (Exception x) { Program.Say(x.Message.Replace("\r", " ").Replace("\n", " ")); }
                            said.Set();
                        }));
                        said.Wait();
                    }
                    BeginInvoke(new Action(Close));
                }) { IsBackground = true };
                t.Start();
            } catch (Exception x) { Program.Say(x.Message.Replace("\r", " ").Replace("\n", " ")); Close(); }
        };
    }

    /** The text in the JSON string that ExecuteScript answers with. */
    static string Unquote(string s) {
        if (s == null || s.Length < 2 || s[0] != '"') return "{\"error\":\"kosong\"}";
        var b = new StringBuilder(s.Length);
        for (int i = 1; i < s.Length - 1; i++) {
            if (s[i] != '\\') { b.Append(s[i]); continue; }
            switch (s[++i]) { case 'n': b.Append('\n'); break; case 'r': b.Append('\r'); break; case 't': b.Append('\t'); break; case 'b': b.Append('\b'); break; case 'f': b.Append('\f'); break;
                case 'u': b.Append((char)Convert.ToInt32(s.Substring(i + 1, 4), 16)); i += 4; break; default: b.Append(s[i]); break; }
        }
        return b.ToString();
    }
}
