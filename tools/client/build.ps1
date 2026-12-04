<#
  Builds The Nest RSPS client: patched RuneLite bundle + signed bootstrap, the launcher,
  a trimmed Java runtime, the "The Nest RSPS.exe" app image, and a zip of it.

    .\tools\client\build.ps1                                  # uses tools\client\client.properties
    .\tools\client\build.ps1 -GameHost thenest.duckdns.org -UpdateUrl http://thenest.duckdns.org/client/bootstrap.json

  Output (tools\client\build\):
    dist\The Nest RSPS\        the app image (run "The Nest RSPS.exe")
    TheNest-Windows.zip    the same, zipped, for players
    publish\                   bootstrap.json(.sig) + artifacts to upload to the update host later

  Needs a JDK 21+ (jlink and jpackage). Found from -Jdk, JAVA_HOME, or Gradle's JDK 21 download.
#>
param(
    [string] $GameHost,
    [string] $UpdateUrl,
    [string] $Jdk,
    [string] $AppVersion = '1.0.0',
    [switch] $SkipZip,
    [switch] $Installer,
    # Output folder; use another one to build while a client from build\dist is running (its files are locked).
    [string] $BuildDir
)
$ErrorActionPreference = 'Stop'
$tool = $PSScriptRoot
$repo = (Resolve-Path (Join-Path $tool '..\..')).Path
$build = if ($BuildDir) { [IO.Path]::GetFullPath($BuildDir) } else { Join-Path $tool 'build' }

function Find-Jdk {
    $candidates = @()
    if ($Jdk) { $candidates += $Jdk }
    if ($env:JAVA_HOME) { $candidates += $env:JAVA_HOME }
    $gradleJdks = Join-Path $HOME '.gradle\jdks'
    if (Test-Path $gradleJdks) {
        $candidates += Get-ChildItem $gradleJdks -Directory | Where-Object { $_.Name -match '21' } | ForEach-Object { $_.FullName }
    }
    foreach ($c in $candidates) {
        foreach ($d in @($c) + @(Get-ChildItem $c -Directory -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName })) {
            if ((Test-Path (Join-Path $d 'bin\jpackage.exe')) -and (Test-Path (Join-Path $d 'bin\jlink.exe'))) { return $d }
        }
    }
    throw 'No JDK 21+ with jlink and jpackage found. Pass -Jdk <path>.'
}

function Remove-BuildDir([string] $path) {
    if (-not $path.StartsWith($build)) { throw "Refusing to delete outside the build folder: $path" }
    if (Test-Path $path) { Remove-Item -Recurse -Force $path }
}

function Invoke-Checked([string] $exe, [string[]] $argList) {
    & $exe @argList
    if ($LASTEXITCODE -ne 0) { throw "$([IO.Path]::GetFileName($exe)) failed with exit code $LASTEXITCODE" }
}

$jdkHome = Find-Jdk
$javac = Join-Path $jdkHome 'bin\javac.exe'
$java = Join-Path $jdkHome 'bin\java.exe'
$jar = Join-Path $jdkHome 'bin\jar.exe'
Write-Host "JDK: $jdkHome"

$classesBuild = Join-Path $build 'classes\build'
$classesLauncher = Join-Path $build 'classes\launcher'
$out = Join-Path $build 'out'
$stage = Join-Path $build 'stage'
$dist = Join-Path $build 'dist'
$publish = Join-Path $build 'publish'
foreach ($d in @($classesBuild, $classesLauncher, $stage, $dist, $publish)) { Remove-BuildDir $d }
New-Item -ItemType Directory -Force $classesBuild, $classesLauncher, $stage, $dist | Out-Null

$common = Get-ChildItem (Join-Path $tool 'src\common') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$buildSrc = Get-ChildItem (Join-Path $tool 'src\buildtool') -Recurse -Filter *.java | ForEach-Object { $_.FullName }
$launcherSrc = Get-ChildItem (Join-Path $tool 'src\launcher') -Recurse -Filter *.java | ForEach-Object { $_.FullName }

Write-Host '== Compiling build tool'
Invoke-Checked $javac (@('--release', '21', '-d', $classesBuild) + $common + $buildSrc)

Write-Host '== Building client bundle'
$overrides = @()
if ($GameHost) { $overrides += "gameHost=$GameHost" }
if ($UpdateUrl) { $overrides += "updateUrl=$UpdateUrl" }
Invoke-Checked $java (@('-cp', $classesBuild, 'isleofsouls.buildtool.IsleBuild', $tool, $repo, $out) + $overrides)

Write-Host '== Compiling launcher'
Invoke-Checked $javac (@('--release', '21', '-d', $classesLauncher) + $common + $launcherSrc)
Copy-Item -Recurse -Force (Join-Path $out 'launcher-resources\*') $classesLauncher
$launcherJar = Join-Path $stage 'launcher.jar'
Invoke-Checked $jar @('--create', '--file', $launcherJar, '--main-class', 'isleofsouls.launcher.Main', '-C', $classesLauncher, '.')
Copy-Item -Recurse (Join-Path $out 'bundle') (Join-Path $stage 'bundle')
Copy-Item -Recurse (Join-Path $out 'bundle') $publish

Write-Host '== Building Java runtime'
$modules = @(
    'java.base', 'java.datatransfer', 'java.desktop', 'java.instrument', 'java.logging', 'java.management',
    'java.naming', 'java.net.http', 'java.prefs', 'java.scripting', 'java.security.jgss', 'java.security.sasl',
    'java.sql', 'java.xml', 'java.xml.crypto', 'jdk.accessibility', 'jdk.charsets', 'jdk.crypto.cryptoki',
    'jdk.crypto.ec', 'jdk.httpserver', 'jdk.localedata', 'jdk.management', 'jdk.naming.dns', 'jdk.net',
    'jdk.unsupported', 'jdk.zipfs',
    'jdk.crypto.mscapi', # Windows-ROOT trust store; RuneLite's trust manager uses it
    'jdk.jfr'            # without it the DiagnosticCommand MBean is empty and RuneLite cannot set JIT directives
) -join ','
$runtime = Join-Path $build 'runtime'
$runtimeStamp = Join-Path $build 'runtime.modules'
if (-not (Test-Path $runtime) -or -not (Test-Path $runtimeStamp) -or ((Get-Content $runtimeStamp -Raw).Trim() -ne "$jdkHome|$modules")) {
    Remove-BuildDir $runtime
    Invoke-Checked (Join-Path $jdkHome 'bin\jlink.exe') @('--add-modules', $modules, '--strip-debug', '--no-header-files',
        '--no-man-pages', '--compress=zip-6', '--output', $runtime)
    Set-Content -Path $runtimeStamp -Value "$jdkHome|$modules" -Encoding ascii
} else {
    Write-Host '   (reusing existing runtime)'
}

Write-Host '== Packaging app image'
$props = @{}
Get-Content (Join-Path $tool 'client.properties') | Where-Object { $_ -match '^\s*([^#=\s]+)\s*=\s*(.*)$' } | ForEach-Object {
    $null = $_ -match '^\s*([^#=\s]+)\s*=\s*(.*)$'; $props[$Matches[1]] = $Matches[2].Trim()
}
$appName = $props['appName']
$jpArgs = @('--type', 'app-image', '--name', $appName, '--input', $stage, '--main-jar', 'launcher.jar',
    '--main-class', 'isleofsouls.launcher.Main', '--runtime-image', $runtime, '--dest', $dist,
    '--app-version', $AppVersion, '--description', "$appName launcher", '--vendor', $appName,
    '--java-options', '-Xmx256m', '--java-options', '-Disleofsouls.bundle=$APPDIR\bundle')
$icon = Join-Path $tool 'config\icon.ico'
if (Test-Path $icon) { $jpArgs += @('--icon', $icon) }
Invoke-Checked (Join-Path $jdkHome 'bin\jpackage.exe') $jpArgs

if (-not $SkipZip) {
    Write-Host '== Zipping'
    $zip = Join-Path $build 'TheNest-Windows.zip'
    if (Test-Path $zip) { Remove-Item -Force $zip }
    Compress-Archive -Path (Join-Path $dist $appName) -DestinationPath $zip -CompressionLevel Optimal
    Write-Host ("   {0} ({1:N0} MB)" -f $zip, ((Get-Item $zip).Length / 1MB))
}

if ($Installer) {
    Write-Host '== Building installer'
    $iscc = @($env:ISCC, "${env:ProgramFiles(x86)}\Inno Setup 6\ISCC.exe", "$env:ProgramFiles\Inno Setup 6\ISCC.exe",
        "$env:LOCALAPPDATA\Programs\Inno Setup 6\ISCC.exe") | Where-Object { $_ -and (Test-Path $_) } | Select-Object -First 1
    if (-not $iscc) {
        Write-Warning 'Inno Setup 6 (ISCC.exe) not found; skipped the installer. Install it from https://jrsoftware.org/isdl.php or set $env:ISCC.'
    } else {
        Invoke-Checked $iscc @("/DAppVersion=$AppVersion", (Join-Path $tool 'installer\TheNest.iss'))
        Write-Host "   $(Join-Path $build 'TheNest-Setup.exe')"
    }
}
Write-Host "Done. App: $(Join-Path $dist $appName)\$appName.exe"
