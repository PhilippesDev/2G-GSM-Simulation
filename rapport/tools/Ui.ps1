# Outil d'interaction : listage des fenetres Java et clics reels (SetCursorPos + mouse_event).
param(
    [ValidateSet('list', 'click', 'type', 'key')][string]$Action = 'list',
    [int]$X, [int]$Y, [string]$Text, [string]$Key = 'ENTER', [int]$WaitMs = 600
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms

if (-not ('NativeUI' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Text;
using System.Collections.Generic;
using System.Runtime.InteropServices;
public static class NativeUI {
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern bool GetCursorPos(out POINT p);
    [DllImport("user32.dll")] public static extern void mouse_event(uint f, uint dx, uint dy, uint d, UIntPtr e);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool SetFocus(IntPtr h);
    [DllImport("user32.dll")] public static extern bool IsWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern int GetClassName(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] public static extern IntPtr GetWindow(IntPtr h, uint cmd);
    [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc cb, IntPtr p);
    [DllImport("user32.dll")] public static extern bool EnumChildWindows(IntPtr parent, EnumProc cb, IntPtr p);
    public delegate bool EnumProc(IntPtr h, IntPtr p);
    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)] public struct POINT { public int X, Y; }

    public class WinInfo { public IntPtr H; public string Title; public string Class; public int L, T, R, B; public uint Pid; }

    public static List<WinInfo> TopWindows(uint[] pids) {
        var list = new List<WinInfo>();
        EnumWindows(delegate(IntPtr h, IntPtr p) {
            var sb = new StringBuilder(512); GetWindowText(h, sb, 512);
            var cn = new StringBuilder(256); GetClassName(h, cn, 256);
            uint pid; GetWindowThreadProcessId(h, out pid);
            foreach (var target in pids) {
                if (pid == target && sb.Length > 0) {
                    RECT r; GetWindowRect(h, out r);
                    list.Add(new WinInfo { H = h, Title = sb.ToString(), Class = cn.ToString(), L = r.Left, T = r.Top, R = r.Right, B = r.Bottom, Pid = pid });
                }
            }
            return true;
        }, IntPtr.Zero);
        return list;
    }
    public static void Click() { mouse_event(0x0002, 0, 0, 0, UIntPtr.Zero); System.Threading.Thread.Sleep(60); mouse_event(0x0004, 0, 0, 0, UIntPtr.Zero); }
}
'@
}
[void][NativeUI]::SetProcessDPIAware()

$javaPids = @(Get-Process java, javaw -ErrorAction SilentlyContinue | ForEach-Object { [uint32]$_.Id })

switch ($Action) {

    'list' {
        Write-Output "--- Fenetres du processus Java (simulateur) ---"
        foreach ($w in [NativeUI]::TopWindows([uint32[]]$javaPids)) {
            "h={0}  '{1}'  [{2}]  rect={3},{4},{5},{6} visible={7}" -f $w.H, $w.Title, $w.Class, $w.L, $w.T, $w.R, $w.B, [NativeUI]::IsWindowVisible($w.H) | Write-Output
        }
        Write-Output "--- Fenetre au premier plan ---"
        $fg = [NativeUI]::GetForegroundWindow()
        $sb = New-Object System.Text.StringBuilder 512
        [void][NativeUI]::GetWindowText($fg, $sb, 512)
        "fg h=$fg title='$($sb.ToString())' class=" + $( $c = New-Object System.Text.StringBuilder 256; [void][NativeUI]::GetClassName($fg, $c, 256); $c.ToString())
    }

    'click' {
        $cur = New-Object NativeUI+POINT
        [void][NativeUI]::GetCursorPos([ref]$cur)
        # amener la zone dans une fenetre Java de premier plan
        $main = [NativeUI]::TopWindows([uint32[]]$javaPids) | Where-Object { $_.Title -eq 'GSM SYMULATION' } | Select-Object -First 1
        $dlgs = [NativeUI]::TopWindows([uint32[]]$javaPids)
        if ($main) { [void][NativeUI]::SetForegroundWindow($main.H) }
        Start-Sleep -Milliseconds 250
        [void][NativeUI]::SetCursorPos($X, $Y)
        Start-Sleep -Milliseconds 200
        [NativeUI]::Click()
        Start-Sleep -Milliseconds $WaitMs
        $after = New-Object NativeUI+POINT
        [void][NativeUI]::GetCursorPos([ref]$after)
        Write-Output "click=$X,$Y cursor=$($after.X),$($after.Y) (avant=$($cur.X),$($cur.Y))"
        Write-Output "--- Fenetres apres clic ---"
        foreach ($w in [NativeUI]::TopWindows([uint32[]]$javaPids)) { "h={0} '{1}' rect={2},{3},{4},{5} visible={6}" -f $w.H, $w.Title, $w.L, $w.T, $w.R, $w.B, [NativeUI]::IsWindowVisible($w.H) | Write-Output }
    }

    'type' {
        Add-Type -AssemblyName System.Windows.Forms
        [System.Windows.Forms.SendKeys]::SendWait($Text)
        Start-Sleep -Milliseconds $WaitMs
        Write-Output "typed='$Text'"
    }

    'key' {
        Add-Type -AssemblyName System.Windows.Forms
        [System.Windows.Forms.SendKeys]::SendWait('{' + $Key + '}')
        Start-Sleep -Milliseconds $WaitMs
        Write-Output "key='$Key'"
    }
}
