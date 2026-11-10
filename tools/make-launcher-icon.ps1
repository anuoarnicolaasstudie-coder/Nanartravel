# Builds the launcher icon (res/mipmap-*/ic_launcher_art.png) from docs/app-icon-source.jpg.
# Run from anywhere with Windows PowerShell:  powershell -File tools/make-launcher-icon.ps1
# -PreviewDir <folder> also writes what a squircle and a circle launcher would show.
param(
    [string]$PreviewDir = '',
    # The square of the picture that fills the icon, in picture pixels.
    [int]$Left = 410,
    [int]$Top = 106,
    [int]$View = 1300
)
$ErrorActionPreference = 'Stop'
$root = Split-Path $PSScriptRoot -Parent
Add-Type -AssemblyName System.Drawing
Add-Type -Path "$PSScriptRoot\LauncherIcon.cs" -ReferencedAssemblies System.Drawing

$picture = [System.Drawing.Bitmap]::FromFile("$root\docs\app-icon-source.jpg")
# Measured in the picture: the flat face runs from 305,137 to 1695,1346, with corners of 207 to 260 px.
# Five pixels inside that, and a radius that stays inside every corner.
$face = New-Object System.Drawing.Rectangle 310, 142, 1380, 1198
$layer = [LauncherIcon]::Layer($picture, $face, 270, $Left, $Top, $View)
$picture.Dispose()

$png = [System.Drawing.Imaging.ImageFormat]::Png
$densities = [ordered]@{ mdpi = 108; hdpi = 162; xhdpi = 216; xxhdpi = 324; xxxhdpi = 432 }
foreach ($density in $densities.Keys) {
    $dir = "$root\app\src\main\res\mipmap-$density"
    New-Item -ItemType Directory -Force $dir | Out-Null
    $scaled = [LauncherIcon]::Resize($layer, $densities[$density])
    $scaled.Save("$dir\ic_launcher_art.png", $png)
    $scaled.Dispose()
    "mipmap-$density\ic_launcher_art.png  $($densities[$density]) px"
}
if ($PreviewDir) {
    foreach ($shape in @{ squircle = 4.5; circle = 2.0 }.GetEnumerator()) {
        $preview = [LauncherIcon]::Preview($layer, 640, $shape.Value)
        $preview.Save("$PreviewDir\icon_$($shape.Key).png", $png)
        $preview.Dispose()
    }
    $whole = [LauncherIcon]::Resize($layer, 640)
    $whole.Save("$PreviewDir\icon_layer.png", $png)
    $whole.Dispose()
}
$layer.Dispose()
