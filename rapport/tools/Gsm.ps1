# Outils de capture et d'interaction avec le simulateur GSM (fenetre Swing "GSM SYMULATION").
# Aucune image n'est fabriquee : "fullwindow" rend le contenu reel de la fenetre via
# PrintWindow(PW_RENDERFULLCONTENT) et "region" copie les pixels reels de l'ecran.
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing

if (-not ('_GsmNative' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Text;
using System.Collections.Generic;
using System.Runtime.InteropServices;
public static class _GsmNative {
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint flags);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int cmd);
    [DllImport("user32.dll")] public static extern bool SetCursorPos(int x, int y);
    [DllImport("user32.dll")] public static extern bool GetCursorPos(out POINT p);
    [DllImport("user32.dll")] public static extern void mouse_event(uint f, uint dx, uint dy, uint d, UIntPtr e);
    [DllImport("user32.dll")] public static extern int GetWindowText(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern int GetClassName(IntPtr h, StringBuilder s, int n);
    [DllImport("user32.dll")] public static extern bool IsWindowVisible(IntPtr h);
    [DllImport("user32.dll")] public static extern IntPtr GetForegroundWindow();
    [DllImport("user32.dll")] public static extern uint GetWindowThreadProcessId(IntPtr h, out uint pid);
    [DllImport("user32.dll")] public static extern bool EnumWindows(EnumProc cb, IntPtr p);
    public delegate bool EnumProc(IntPtr h, IntPtr p);
    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }
    [StructLayout(LayoutKind.Sequential)] public struct POINT { public int X, Y; }

    public static IntPtr FindMainWindow() {
        IntPtr found = IntPtr.Zero;
        EnumWindows(delegate(IntPtr h, IntPtr p) {
            if (!IsWindowVisible(h)) return true;
            var t = new StringBuilder(256); GetWindowText(h, t, 256);
            var c = new StringBuilder(128); GetClassName(h, c, 128);
            if (t.ToString() == "GSM SYMULATION" && c.ToString() == "SunAwtFrame") { found = h; return false; }
            return true;
        }, IntPtr.Zero);
        return found;
    }

    public static List<string> ListJavaWindows() {
        var list = new List<string>();
        EnumWindows(delegate(IntPtr h, IntPtr p) {
            var t = new StringBuilder(256); GetWindowText(h, t, 256);
            var c = new StringBuilder(128); GetClassName(h, c, 128);
            uint pid; GetWindowThreadProcessId(h, out pid);
            string pname = "";
            try { pname = System.Diagnostics.Process.GetProcessById((int)pid).ProcessName; } catch {}
            if ((pname == "java" || pname == "javaw") && t.Length > 0 && IsWindowVisible(h)) {
                RECT r; GetWindowRect(h, out r);
                list.Add("h=" + h + " '" + t + "' [" + c + "] rect=" + r.Left + "," + r.Top + "," + r.Right + "," + r.Bottom);
            }
            return true;
        }, IntPtr.Zero);
        return list;
    }
}
'@
}
[void][_GsmNative]::SetProcessDPIAware()

function Report-Failure([string]$msg) {
    $script:Failed = $true
    Write-Output "ECHEC: $msg"
}

function Save-WindowImage([string]$Path) {
    $h = [_GsmNative]::FindMainWindow()
    if ($h -eq [IntPtr]::Zero) { Report-Failure "fenetre 'GSM SYMULATION' introuvable"; return }
    [void][_GsmNative]::ShowWindow($h, 9)
    [void][_GsmNative]::SetForegroundWindow($h)
    Start-Sleep -Milliseconds 900

    $r = New-Object '_GsmNative+RECT'
    [void][_GsmNative]::GetWindowRect($h, [ref]$r)
    $w = $r.Right - $r.Left
    $hh = $r.Bottom - $r.Top
    if ($w -le 0 -or $hh -le 0) { Report-Failure "rect fenetre invalide"; return }

    $bmp = New-Object System.Drawing.Bitmap($w, $hh)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $hdc = $g.GetHdc()
    $ok = [_GsmNative]::PrintWindow($h, $hdc, 2)
    $g.ReleaseHdc($hdc)
    $g.Dispose()

    # controle : l'image ne doit pas etre uniforme
    $colors = @()
    for ($y = 10; $y -lt $hh; $y += [Math]::Max(10, [int]($hh / 8))) {
        for ($x = 10; $x -lt $w; $x += [Math]::Max(10, [int]($w / 8))) {
            $colors += $bmp.GetPixel($x, $y).ToArgb()
        }
    }
    $distinct = ($colors | Select-Object -Unique).Count

    if ($ok -and $distinct -gt 3) {
        $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
        $bmp.Dispose()
        Write-Output "CAPTURE OK (PrintWindow) $Path  ${w}x${hh} couleurs=$distinct"
    } else {
        $bmp.Dispose()
        Write-Output "PrintWindow insuffisant (ok=$ok couleurs=$distinct) -> copie ecran reelle"
        $bmp = New-Object System.Drawing.Bitmap($w, $hh)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $g.CopyFromScreen($r.Left, $r.Top, 0, 0, (New-Object System.Drawing.Size($w, $hh)))
        $g.Dispose()
        $colors2 = @()
        for ($y = 10; $y -lt $hh; $y += [Math]::Max(10, [int]($hh / 8))) {
            for ($x = 10; $x -lt $w; $x += [Math]::Max(10, [int]($w / 8))) { $colors2 += $bmp.GetPixel($x, $y).ToArgb() }
        }
        if (($colors2 | Select-Object -Unique).Count -le 3) { $bmp.Dispose(); Report-Failure "image vide"; return }
        $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
        $bmp.Dispose()
        Write-Output "CAPTURE OK (ecran) $Path  ${w}x${hh}"
    }
    $len = (Get-Item $Path).Length
    if ($len -lt 3000) { Report-Failure "fichier trop petit ($len octets)" }
}

function Get-JavaDialogWindows {
    # fenetres de dialogue visibles (SunAwtDialog) du processus Java, hors fenetre principale
    $result = @()
    $wins = [_GsmNative]::ListJavaWindows()
    foreach ($line in $wins) {
        if ($line -match "\[SunAwtDialog\]") {
            $h = [regex]::Match($line, 'h=(\d+)').Groups[1].Value
            $t = [regex]::Match($line, "'([^']*)'").Groups[1].Value
            $m = [regex]::Match($line, 'rect=(-?\d+),(-?\d+),(-?\d+),(-?\d+)')
            $result += [pscustomobject]@{
                H = [IntPtr][long]$h; Title = $t
                L = [int]$m.Groups[1].Value; T = [int]$m.Groups[2].Value
                R = [int]$m.Groups[3].Value; B = [int]$m.Groups[4].Value
            }
        }
    }
    return $result
}

function Save-WindowWithDialogs([string]$Path) {
    # 1) fenetre principale (PrintWindow)
    $h = [_GsmNative]::FindMainWindow()
    if ($h -eq [IntPtr]::Zero) { Report-Failure "fenetre 'GSM SYMULATION' introuvable"; return $null }
    [void][_GsmNative]::SetForegroundWindow($h)
    Start-Sleep -Milliseconds 700
    $r = New-Object '_GsmNative+RECT'
    [void][_GsmNative]::GetWindowRect($h, [ref]$r)
    $w = $r.Right - $r.Left; $hh = $r.Bottom - $r.Top
    $bmp = New-Object System.Drawing.Bitmap($w, $hh)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $hdc = $g.GetHdc(); $ok = [_GsmNative]::PrintWindow($h, $hdc, 2); $g.ReleaseHdc($hdc); $g.Dispose()
    $dialogs = Get-JavaDialogWindows
    foreach ($d in $dialogs) {
        $dw = $d.R - $d.L; $dh = $d.B - $d.T
        if ($dw -le 0 -or $dh -le 0) { continue }
        $dbmp = New-Object System.Drawing.Bitmap($dw, $dh)
        $dg = [System.Drawing.Graphics]::FromImage($dbmp)
        $dhdc = $dg.GetHdc(); $dok = [_GsmNative]::PrintWindow($d.H, $dhdc, 2); $dg.ReleaseHdc($dhdc); $dg.Dispose()
        if (-not $dok) { $dbmp.Dispose(); continue }
        # ombre legere pour montrer que la boite est au premier plan (reference reelle : positionnement reel)
        $g2 = [System.Drawing.Graphics]::FromImage($bmp)
        $g2.DrawImage($dbmp, ($d.L - $r.Left), ($d.T - $r.T))
        # curseur reel : copie des pixels reels de l'ecran autour de la position du pointeur
        $cp = New-Object '_GsmNative+POINT'
        [void][_GsmNative]::GetCursorPos([ref]$cp)
        $cs = 27
        $cb = New-Object System.Drawing.Bitmap($cs, $cs)
        $cg = [System.Drawing.Graphics]::FromImage($cb)
        $cg.CopyFromScreen($cp.X - 1, $cp.Y - 1, 0, 0, (New-Object System.Drawing.Size($cs, $cs)))
        $cg.Dispose()
        $g2.DrawImage($cb, $cp.X - 1, $cp.Y - 1)
        $cg = $null; $cb.Dispose()
        $g2.Dispose(); $dbmp.Dispose()
        Write-Output "  + dialogue '$($d.Title)' compose a $($d.L - $r.Left),$($d.T - $r.T)"
    }
    # curseur reel (pixels d'ecran) pour la capture principale
    $cp = New-Object '_GsmNative+POINT'
    [void][_GsmNative]::GetCursorPos([ref]$cp)
    $cs = 27
    $cb = New-Object System.Drawing.Bitmap($cs, $cs)
    $cg = [System.Drawing.Graphics]::FromImage($cb)
    $cg.CopyFromScreen($cp.X - 1, $cp.Y - 1, 0, 0, (New-Object System.Drawing.Size($cs, $cs)))
    $cg.Dispose()
    $g3 = [System.Drawing.Graphics]::FromImage($bmp)
    $g3.DrawImage($cb, $cp.X - 1, $cp.Y - 1)
    $g3.Dispose(); $cb.Dispose()

    $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    $len = (Get-Item $Path).Length
    if (-not $ok -or $len -lt 3000) { Report-Failure "capture principale invalide (ok=$ok, $len octets)"; return $null }
    Write-Output "CAPTURE OK $Path  ${w}x${hh} dialogues=$(@($dialogs).Count)"
    return $dialogs
}

function Format-JavaWindows {
    foreach ($line in [_GsmNative]::ListJavaWindows()) { Write-Output $line }
}

function Save-RegionImage([string]$Path, [int]$X, [int]$Y, [int]$W, [int]$H) {
    $bmp = New-Object System.Drawing.Bitmap($W, $H)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.CopyFromScreen($X, $Y, 0, 0, (New-Object System.Drawing.Size($W, $H)))
    $g.Dispose()
    $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
    Write-Output "CAPTURE REGION OK $Path  ${W}x${H}"
}

function Invoke-RealClick([int]$X, [int]$Y, [int]$WaitMs = 700) {
    $h = [_GsmNative]::FindMainWindow()
    if ($h -ne [IntPtr]::Zero) { [void][_GsmNative]::SetForegroundWindow($h) }
    Start-Sleep -Milliseconds 300
    [void][_GsmNative]::SetCursorPos($X, $Y)
    Start-Sleep -Milliseconds 200
    $p = New-Object '_GsmNative+POINT'
    [void][_GsmNative]::GetCursorPos([ref]$p)
    if ($p.X -ne $X -or $p.Y -ne $Y) { Report-Failure "curseur non deplace en $X,$Y (reel $($p.X),$($p.Y))"; return }
    [_GsmNative]::mouse_event(0x0002, 0, 0, 0, [UIntPtr]::Zero)
    Start-Sleep -Milliseconds 80
    [_GsmNative]::mouse_event(0x0004, 0, 0, 0, [UIntPtr]::Zero)
    Start-Sleep -Milliseconds $WaitMs
    Write-Output "CLIC REEL $X,$Y"
}

function Get-CursorPosition { $p = New-Object '_GsmNative+POINT'; [void][_GsmNative]::GetCursorPos([ref]$p); return "$($p.X),$($p.Y)" }

$script:Failed = $false
