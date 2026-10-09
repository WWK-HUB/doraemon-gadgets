param([string[]]$Tasks = @('build'))
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot
$localJdk = Join-Path $PSScriptRoot '.tools/jdk17/jdk-17.0.20.1+1'
if (Test-Path -LiteralPath (Join-Path $localJdk 'bin/java.exe')) { $env:JAVA_HOME = $localJdk }
& (Join-Path $PSScriptRoot 'gradlew.bat') --console=plain @Tasks
exit $LASTEXITCODE
