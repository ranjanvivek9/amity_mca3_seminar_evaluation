param([switch]$Run)
$ErrorActionPreference = 'Stop'

$candidates = @()
if ($env:JAVA_HOME) { $candidates += (Join-Path $env:JAVA_HOME 'bin') }
$candidates += @(
    'C:\Program Files\Java\jdk-17.0.5.8-hotspot\bin',
    'C:\Program Files\Java\jdk-17\bin'
)
$javaBin = $null
foreach ($candidate in $candidates) {
    if (Test-Path -LiteralPath (Join-Path $candidate 'javac.exe')) { $javaBin = $candidate; break }
}
if (-not $javaBin) {
    $javacCommand = Get-Command javac -ErrorAction SilentlyContinue
    if ($javacCommand) { $javaBin = Split-Path -Parent $javacCommand.Source }
}
if (-not $javaBin) { throw 'JDK 17 or newer was not found. Set JAVA_HOME to a JDK installation.' }

$root = $PSScriptRoot
Set-Location -LiteralPath $root
$classes = Join-Path $root 'build\classes'
$jarPath = Join-Path $root 'build\local-java-analyzer.jar'
New-Item -ItemType Directory -Path $classes -Force | Out-Null
$sources = @(Get-ChildItem -LiteralPath (Join-Path $root 'src\main\java') -Recurse -Filter '*.java' | ForEach-Object { $_.FullName })
if ($sources.Count -eq 0) { throw 'No Java source files were found.' }
& (Join-Path $javaBin 'javac.exe') --add-modules jdk.compiler -encoding UTF-8 -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw "Compilation failed with exit code $LASTEXITCODE." }
& (Join-Path $javaBin 'jar.exe') --create --file $jarPath --main-class edu.minorproject.analyzer.Main -C $classes .
if ($LASTEXITCODE -ne 0) { throw "JAR packaging failed with exit code $LASTEXITCODE." }
Write-Host "Built $jarPath"
if ($Run) {
    & (Join-Path $javaBin 'java.exe') --add-modules jdk.compiler -jar $jarPath
}
