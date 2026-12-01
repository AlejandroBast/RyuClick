# Genera rc-desktop\build\exe\RyuClick-<version>.exe: un solo ejecutable con la app y su Java.
# Uso (desde la raiz del repo):  .\packaging\windows\build-exe.ps1
# Requiere Android Studio (su JDK) y Windows con .NET Framework 4.x (viene de serie).
$ErrorActionPreference = 'Stop'
$root = Resolve-Path (Join-Path $PSScriptRoot '..\..')
Set-Location $root

if (-not $env:JAVA_HOME) { $env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr' }
$jdk = $env:JAVA_HOME

$source = Get-Content 'rc-desktop\src\main\java\com\ryuclick\desktop\RyuClickDesktop.java' -Raw
if ($source -notmatch 'VERSION = "([0-9.]+)"') { throw 'No se encontro VERSION en RyuClickDesktop.java' }
$version = $Matches[1]
Write-Host "RyuClick $version"

& .\gradlew.bat :rc-desktop:installDist -q
if ($LASTEXITCODE -ne 0) { throw 'Fallo la compilacion' }

$out = 'rc-desktop\build\exe'
$stage = Join-Path $out 'stage'
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory -Force $stage | Out-Null

# Java incluido: copia del JDK sin las herramientas de desarrollo.
Copy-Item $jdk (Join-Path $stage 'runtime') -Recurse
$runtime = Join-Path $stage 'runtime'
Get-ChildItem (Join-Path $runtime 'bin') -Filter *.exe |
    Where-Object { $_.Name -notin @('java.exe', 'javaw.exe', 'keytool.exe') } | Remove-Item -Force
Remove-Item (Join-Path $runtime 'lib\ct.sym'), (Join-Path $runtime 'lib\src.zip') -Force -ErrorAction SilentlyContinue
Get-ChildItem $runtime -Recurse -Include *.lib, *.pdb, *.map | Remove-Item -Force
Remove-Item (Join-Path $runtime 'include'), (Join-Path $runtime 'jmods'), (Join-Path $runtime 'demo') `
    -Recurse -Force -ErrorAction SilentlyContinue

Copy-Item 'rc-desktop\build\install\rc-desktop\lib' (Join-Path $stage 'lib') -Recurse

Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip = Join-Path $out 'app.zip'
[System.IO.Compression.ZipFile]::CreateFromDirectory((Resolve-Path $stage), (Join-Path (Resolve-Path $out) 'app.zip'),
    [System.IO.Compression.CompressionLevel]::Optimal, $false)

# Icono: un .ico con la imagen PNG del launcher dentro (formato valido desde Windows Vista).
$png = [System.IO.File]::ReadAllBytes((Resolve-Path 'rc-mobile\src\main\res\mipmap-xxxhdpi\ic_launcher.png'))
$ico = New-Object System.IO.MemoryStream
$w = New-Object System.IO.BinaryWriter $ico
$w.Write([uint16]0); $w.Write([uint16]1); $w.Write([uint16]1)
$w.Write([byte]0); $w.Write([byte]0); $w.Write([byte]0); $w.Write([byte]0)
$w.Write([uint16]1); $w.Write([uint16]32); $w.Write([uint32]$png.Length); $w.Write([uint32]22)
$w.Write($png); $w.Flush()
$icoPath = Join-Path $out 'ryuclick.ico'
[System.IO.File]::WriteAllBytes($icoPath, $ico.ToArray())

$build = (Get-FileHash $zip -Algorithm SHA256).Hash.Substring(0, 12).ToLowerInvariant()
$versionCs = Join-Path $out 'AppInfo.cs'
Set-Content $versionCs "[assembly: System.Reflection.AssemblyVersion(`"$version.0`")]
[assembly: System.Reflection.AssemblyFileVersion(`"$version.0`")]
static class AppInfo { public const string Version = `"$version`"; public const string Build = `"$build`"; }" -Encoding UTF8

$fw = Join-Path $env:WINDIR 'Microsoft.NET\Framework64\v4.0.30319'
$exe = Join-Path $out "RyuClick-$version.exe"
& (Join-Path $fw 'csc.exe') /nologo /target:winexe /optimize+ /platform:x64 "/out:$exe" "/win32icon:$icoPath" `
    "/resource:$zip,app.zip" "/reference:$fw\System.IO.Compression.dll" `
    "/reference:$fw\System.IO.Compression.FileSystem.dll" /reference:System.Windows.Forms.dll `
    (Join-Path $PSScriptRoot 'Launcher.cs') $versionCs
if ($LASTEXITCODE -ne 0) { throw 'Fallo el compilador C#' }

$size = [math]::Round((Get-Item $exe).Length / 1MB, 1)
Write-Host "Listo: $exe ($size MB)"
