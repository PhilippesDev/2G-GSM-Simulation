# Fermeture d'une boite de dialogue Java en cliquant sur son bouton (OK de preference, sinon Annuler).
# La position du bouton n'est PAS supposee : elle est detecue sur des copies pixels reelles de la boite,
# en cherchant des clics qui font disparaitre la boite.
param(
    [Parameter(Mandatory = $true)][string]$Title,
    [int]$MaxClicks = 4
)
. 'C:\TP1\java-gsm-network-simulation-main\rapport\tools\Gsm.ps1'

function Get-DialogByTitle([string]$t) {
    return Get-JavaDialogWindows | Where-Object { $_.Title -eq $t } | Select-Object -First 1
}

$d = Get-DialogByTitle $Title
if (-not $d) { Write-Output "ECHEC: dialogue '$Title' absent"; exit 1 }
$w = $d.R - $d.L; $h = $d.B - $d.T
Write-Output "dialogue '$Title' $($d.L),$($d.T),${w}x$h"

# region du contenu de la boite (les ~31 px du haut sont la barre de titre)
$contentY = $d.T + 32
$contentH = $h - 32
$scan = "C:\TP1\java-gsm-network-simulation-main\rapport\tools\_dialog_scan.png"
Save-RegionImage $scan $d.L $contentY $w $contentH | Out-Null

$bmp = New-Object System.Drawing.Bitmap($scan)
# Le bouton par defaut est entoure d'un liseré bleu-gris fonce (0x6C6C6C..0x7B7B7B environ) :
# on compte uniquement NUANCES DE GRIS (bouton) pour ignorer les textes colores comme l'icone.
$rowDark = @{}
$colDark = @{}
for ($y = 2; $y -lt $contentH - 2; $y++) { $rowDark[$y] = 0 }
for ($x = 0; $x -lt $w; $x++) { $colDark[$x] = 0 }
for ($y = 2; $y -lt $contentH - 2; $y++) {
    for ($x = 0; $x -lt $w - 1; $x++) {
        $c = $bmp.GetPixel($x, $y)
        $isGray = ([Math]::Abs([int]$c.R - [int]$c.G) -le 18) -and ([Math]::Abs([int]$c.G - [int]$c.B) -le 18)
        if ($isGray -and $c.R -ge 60 -and $c.R -le 135) { $rowDark[$y]++; $colDark[$x]++ }
    }
}
$bmp.Dispose()

$rowCandidates = @($rowDark.GetEnumerator() | Where-Object { $_.Value -ge 3 } | Sort-Object Key | ForEach-Object { $_.Key })
if ($rowCandidates.Count -eq 0) { Write-Output "ECHEC: bord de bouton non trouve dans '$Title'"; exit 1 }
$top = ($rowCandidates | Select-Object -First 1)
$bottom = ($rowCandidates | Select-Object -Last 1)
$clickY = $contentY + [int](($top + $bottom) / 2)

$colCandidates = @($colDark.GetEnumerator() | Where-Object { $_.Value -ge 2 } | Sort-Object Key | ForEach-Object { $_.Key })
if ($colCandidates.Count -eq 0) { Write-Output "ECHEC: bord horizontal de bouton non trouve"; exit 1 }
$cx0 = $colCandidates | Select-Object -First 1
$cx1 = $colCandidates | Select-Object -Last 1
Write-Output "bouton detecte: x=$($d.L + $cx0)..$($d.L + $cx1) y=$clickY (lignes $top..$bottom)"
if ($cx1 - $cx0 -lt 8) {
    $candidatesX = @([int]($d.L + $w * 0.5))
} else {
    $candidatesX = @([int](($d.L + $cx0 + $d.L + $cx1) / 2))
}

foreach ($cx in $candidatesX) {
    Invoke-RealClick -X $cx -Y $clickY -WaitMs 900 | Out-Null
    if (-not (Get-DialogByTitle $Title)) {
        Write-Output "dialogue '$Title' ferme (clic $cx,$clickY)"
        exit 0
    }
}
Write-Output "ECHEC: impossible de fermer '$Title'"
exit 1
