# A window in front of everything that writes down every time Windows makes a taskbar button flash.
param([string]$Catatan, [int]$Detik = 60)
Add-Type -ReferencedAssemblies System.Windows.Forms, System.Drawing -TypeDefinition @'
using System; using System.IO; using System.Text; using System.Windows.Forms; using System.Runtime.InteropServices;
public class Depan : Form {
  [DllImport("user32.dll")] static extern bool RegisterShellHookWindow(IntPtr h);
  [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern uint RegisterWindowMessage(string s);
  [DllImport("user32.dll", CharSet = CharSet.Unicode)] static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
  [DllImport("user32.dll")] static extern bool SystemParametersInfo(uint a, uint b, IntPtr c, uint d);
  [DllImport("user32.dll")] static extern IntPtr GetForegroundWindow();
  uint m; string f; IntPtr was;
  public Depan(string f, int s) { this.f = f; Text = "Depan"; TopMost = true; Width = 420; Height = 300; StartPosition = FormStartPosition.Manual; Left = 20; Top = 420; var t = new Timer(); t.Interval = s * 1000; t.Tick += (a, b) => Close(); t.Start();
    var u = new Timer(); u.Interval = 100; u.Tick += (a, b) => { var h = GetForegroundWindow(); if (h != was) { was = h; var w = new StringBuilder(200); GetWindowText(h, w, 200); File.AppendAllText(f, "depan " + DateTime.Now.ToString("HH:mm:ss.fff") + " " + w + "\n"); } }; u.Start(); }
  protected override void OnMouseDown(MouseEventArgs e) { base.OnMouseDown(e); File.AppendAllText(f, "kunci " + SystemParametersInfo(0x2001, 0, (IntPtr)200000, 0) + "\n"); }
  protected override void OnHandleCreated(EventArgs e) { base.OnHandleCreated(e); m = RegisterWindowMessage("SHELLHOOK"); RegisterShellHookWindow(Handle); File.AppendAllText(f, "siap\n"); }
  protected override void WndProc(ref Message x) { if (m != 0 && x.Msg == m && ((long)x.WParam & 0xffff) == 0x8006) { var s = new StringBuilder(200); GetWindowText(x.LParam, s, 200); File.AppendAllText(f, "kedip " + DateTime.Now.ToString("HH:mm:ss.fff") + " " + s + "\n"); } base.WndProc(ref x); }
}
'@
[System.Windows.Forms.Application]::Run((New-Object Depan $Catatan, $Detik))
