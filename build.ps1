# Builds the DSH Open File Bridge plugin with the IDE's bundled JDK.
# Usage: powershell -File build.ps1 [-IdeRoot "D:\Program Files\JetBrains\IntelliJ IDEA 2026.3"]
param(
  [string]$IdeRoot = "D:\Program Files\JetBrains\IntelliJ IDEA 2026.3"
)
$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path

$javac = Join-Path $IdeRoot "jbr\bin\javac.exe"
if (-not (Test-Path $javac)) { throw "javac not found under $IdeRoot\jbr" }

$classes = Join-Path $here "classes"
$out = Join-Path $here "releases"
if (Test-Path $classes) { Remove-Item $classes -Recurse -Force }
if (-not (Test-Path $out)) { New-Item -ItemType Directory -Force $out | Out-Null }
New-Item -ItemType Directory -Force $classes | Out-Null

# Platform + Java plugin jars; FilenameIndex/OpenFileDescriptor live in these.
$cp = @()
$cp += Get-ChildItem (Join-Path $IdeRoot "lib") -Filter "*.jar" -ErrorAction SilentlyContinue | ForEach-Object { $_.FullName }
foreach ($plugin in @("java", "jcef-plugin", "platform-api")) {
  $dir = Join-Path $IdeRoot "plugins\$plugin\lib"
  if (Test-Path $dir) {
    $cp += Get-ChildItem $dir -Filter "*.jar" | ForEach-Object { $_.FullName }
    $modules = Join-Path $dir "modules"
    if (Test-Path $modules) {
      $cp += Get-ChildItem $modules -Filter "*.jar" | ForEach-Object { $_.FullName }
    }
  }
}
$classpath = (($cp | Select-Object -Unique) | ForEach-Object { $_ -replace '\\', '/' }) -join ';'

$argFile = Join-Path $here "compile.args"
$lines = @()
$lines += "-classpath"
$lines += ('"' + $classpath + '"')
$lines += "-encoding"
$lines += "UTF-8"
$lines += "--release"
$lines += "17"
$lines += "-d"
$lines += ('"' + ($classes -replace '\\', '/') + '"')
$sources = Get-ChildItem (Join-Path $here "src") -Recurse -Filter "*.java" | ForEach-Object { '"' + ($_.FullName -replace '\\', '/') + '"' }
$lines += $sources
[System.IO.File]::WriteAllLines($argFile, $lines, (New-Object System.Text.UTF8Encoding($false)))

& $javac "@$argFile"
if ($LASTEXITCODE -ne 0) { throw "javac failed with exit $LASTEXITCODE" }

# plugin.xml must sit at the jar root; icons are referenced as /icons/...
New-Item -ItemType Directory -Force (Join-Path $classes "META-INF") | Out-Null
Copy-Item (Join-Path $here "META-INF\plugin.xml") (Join-Path $classes "META-INF\plugin.xml") -Force
Copy-Item (Join-Path $here "icons") $classes -Recurse -Force

# Use the JDK jar tool, not Compress-Archive: .NET writes backslash entry names,
# which makes IntelliJ's jar filesystem miss META-INF/plugin.xml (plugin vanishes).
$jarTool = "C:\Program Files\Java\jdk-17\bin\jar.exe"
if (-not (Test-Path $jarTool)) { throw "jar.exe not found at $jarTool; install JDK 17 or edit this path" }
$jar = Join-Path $out "dsh-idea-bridge.jar"
if (Test-Path $jar) { Remove-Item $jar -Force }
& $jarTool --create --file $jar -C $classes .
if ($LASTEXITCODE -ne 0) { throw "jar tool failed with exit $LASTEXITCODE" }
Write-Host "built $jar"
