param(
    [Parameter(Position = 0)]
    [ValidateSet('status', 'receive', 'handoff')]
    [string]$Action = 'status',
    [string]$Branch,
    [string]$ExpectedSha,
    [string[]]$Paths = @(),
    [string]$Message,
    [ValidateSet('local', 'cloud')]
    [string]$To,
    [string]$Context
)
$ErrorActionPreference = 'Stop'
$syncArgs = @((Join-Path $PSScriptRoot 'sync_project.py'), $Action)
foreach ($option in @(
    @('--branch', $Branch), @('--expected-sha', $ExpectedSha),
    @('--message', $Message), @('--to', $To), @('--context', $Context)
)) {
    if ($option[1]) { $syncArgs += $option }
}
foreach ($path in $Paths) { $syncArgs += @('--path', $path) }
if (Get-Command python -ErrorAction SilentlyContinue) { & python @syncArgs }
elseif (Get-Command python3 -ErrorAction SilentlyContinue) { & python3 @syncArgs }
else { throw 'Python 3.9+ is required.' }
exit $LASTEXITCODE
