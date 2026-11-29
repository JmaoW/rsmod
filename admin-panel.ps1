# Builds and opens the Isle of Souls admin panel (server/admin-panel).
#
#   .\admin-panel.ps1              build the panel if needed, then run it and open the page
#   .\admin-panel.ps1 -NoBuild     run the panel as last built
#   .\admin-panel.ps1 -NoBrowser   do not open the page
#
# The panel runs the game server itself: do not also start the server from IntelliJ or gradlew run.
param(
    [switch]$NoBuild,
    [switch]$NoBrowser
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$launcher = Join-Path $root 'server\admin-panel\build\install\admin-panel\bin\admin-panel.bat'

if (-not $NoBuild) {
    Write-Host 'Building the admin panel...'
    & (Join-Path $root 'gradlew.bat') ':server:admin-panel:installDist' '--console=plain' '-q'
    if ($LASTEXITCODE -ne 0) {
        Write-Host 'The build failed. If the panel is already running, close it first (its files are in use), or use -NoBuild.'
        exit $LASTEXITCODE
    }
}

if (-not (Test-Path $launcher)) {
    Write-Host 'The panel is not built yet; run this script without -NoBuild.'
    exit 1
}

$panelArgs = @('--root', $root)
if ($NoBrowser) { $panelArgs += '--no-browser' }
& $launcher @panelArgs
