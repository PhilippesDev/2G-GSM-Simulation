# Outils de capture d'ecran reelle de la fenetre du simulateur GSM "GSM SYMULATION".
# La capture est faite via PrintWindow (contenu reel de la fenetre Swing, inclut les
# boites de dialogue) ; les regions "au premier plan" utilisent CopyFromScreen.
param(
    [Parameter(Mandatory = $true)][ValidateSet('fullwindow', 'region', 'dialogs')][string]$Mode,
    [Parameter(Mandatory = $true)][string]$Out,
    [string]$Title = '*GSM SYMULATION*',
    [int]$X, [int]$Y, [int]$W, [int]$H
)

$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
Add-Type -AssemblyName System.Windows.Forms

if (-not ('NativeWin' -as [type])) {
    Add-Type -TypeDefinition @'
using System;
using System.Text;
using System.Runtime.InteropServices;
public static class NativeWin {
    [DllImport("user32.dll")] public static extern bool SetProcessDPIAware();
    [DllImport("user32.dll")] public static extern bool GetWindowRect(IntPtr h, out RECT r);
    [DllImport("user32.dll")] public static extern bool PrintWindow(IntPtr h, IntPtr hdc, uint flags);
    [DllImport("user32.dll")] public static extern bool SetForegroundWindow(IntPtr h);
    [DllImport("user32.dll")] public static extern bool ShowWindow(IntPtr h, int cmd);
    [StructLayout(LayoutKind.Sequential)] public struct RECT { public int Left, Top, Right, Bottom; }
}
'@
}

[void][NativeWin]::SetProcessDPIAware()

function New-PngCapture {
    param([System.Drawing.Rectangle]$Rect, [string]$Path)
    $bmp = New-Object System.Drawing.Bitmap($Rect.Width, $Rect.Height)
    $g = [System.Drawing.Graphics]::FromImage($bmp)
    $g.CopyFromScreen($Rect.Location, [System.Drawing.Point]::Empty, $Rect.Size)
    $g.Dispose()
    $dir = Split-Path -Parent $Path
    if ($dir -and -not (Test-Path $dir)) { New-Item -ItemType Directory -Force -Path $dir | Out-Null }
    $bmp.Save($Path, [System.Drawing.Imaging.ImageFormat]::Png)
    $bmp.Dispose()
}

switch ($Mode) {

    'fullwindow' {
        $proc = Get-Process | Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -like $Title } | Select-Object -First 1
        if (-not $proc) { throw "Fenetre '$Title' introuvable : aucune capture." }
        [void][NativeWin]::ShowWindow($proc.MainWindowHandle, 9) # SW_RESTORE
        [void][NativeWin]::SetForegroundWindow($proc.MainWindowHandle)
        Start-Sleep -Milliseconds 700

        $r = New-Object NativeWin+RECT
        [void][NativeWin]::GetWindowRect($proc.MainWindowHandle, [ref]$r)
        $w = $r.Right - $r.Left
        $h = $r.Bottom - $r.Top
        Write-Output "window=$($proc.MainWindowTitle) rect=$($r.Left),$($r.Top),${w}x$h"

        $bmp = New-Object System.Drawing.Bitmap($w, $h)
        $g = [System.Drawing.Graphics]::FromImage($bmp)
        $hdc = $g.GetHdc()
        $ok = [NativeWin]::PrintWindow($proc.MainWindowHandle, $hdc, 2)  # PW_RENDERFULLCONTENT
        $g.ReleaseHdc($hdc)
        $g.Dispose()

        # Verification : l'image ne doit pas etre vide (sinon PrintWindow a echoue)
        $probe = @()
        foreach ($px in @(@(50, 20), @(300, 300), @($w - 60, 200), @(20, $h - 40))) {
            $probe += $bmp.GetPixel([Math]::Min($px[0], $w - 1), [Math]::Min($px[1], $h - 1)).ToArgb()
        }
        if ($ok -and -not (($probe | Select-Object -Unique).Count -eq 1)) {
            $bmp.Save($Out, [System.Drawing.Imaging.ImageFormat]::Png)
            $bmp.Dispose()
            Write-Output "printwindow=OK -> $Out"
        } else {
            $bmp.Dispose()
            Write-Output "printwindow=VIDE, repli CopyFromScreen ($($probe | Select-Object -Unique).Count couleur(s))"
            [void][NativeWin]::SetForegroundWindow($proc.MainWindowHandle)
            Start-Sleep -Milliseconds 500
            New-PngCapture -Rect (New-Object System.Drawing.Rectangle($r.Left, $r.Top, $w, $h)) -Path $Out
            Write-Output "screen -> $Out"
        }
        Get-Item $Out | Select-Object FullName, Length
    }

    'region' {
        New-PngCapture -Rect (New-Object System.Drawing.Rectangle($X, $Y, $W, $H)) -Path $Out
        Get-Item $Out | Select-Object FullName, Length
    }

    'dialogs' {
        # liste les fenetres de premier plan (commandes / titres) pour diagnostiquer
        Get-Process | Where-Object { $_.MainWindowHandle -ne 0 -and $_.MainWindowTitle -ne '' } |
            Select-Object Id, ProcessName, MainWindowTitle | Format-Table -AutoSize | Out-String | Write-Output
    }
}
