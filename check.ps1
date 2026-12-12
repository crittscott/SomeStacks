#requires -Version 7.0
# Formats the sources, compiles every source set, runs the check rules, and prints only findings the baseline does not know.
# Exit 0: nothing new blocks. Exit 1: new blocking findings or a compile error. Exit 2: the check itself could not run.
# -UpdateBaseline is the owner's: it accepts every current finding as known.
[CmdletBinding()]
param([switch]$UpdateBaseline)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$gradle = Join-Path $root 'gradlew.bat'
$reflow = Join-Path (Split-Path $root) 'scripts/reflow-comments.py'
$directory = Join-Path $root '.validation/check'
New-Item -ItemType Directory -Force -Path $directory | Out-Null
$log = Join-Path $directory 'check.log'
Set-Content -LiteralPath $log -Value '' -Encoding utf8NoBOM

function Invoke-Logged([string]$File, [string[]]$Arguments) {
    Add-Content -LiteralPath $log -Value ("=== $File " + ($Arguments -join ' ')) -Encoding utf8NoBOM
    $output = & $File @Arguments 2>&1 | ForEach-Object { "$_" }
    $code = $LASTEXITCODE
    Add-Content -LiteralPath $log -Value $output -Encoding utf8NoBOM
    return [pscustomobject]@{ Code = $code; Output = $output }
}

Push-Location $root
try {
    $result = Invoke-Logged $gradle @('spotlessApply', '--console=plain')
    if ($result.Code -ne 0) { Write-Host "check: spotlessApply failed; see $log"; exit 2 }
    if (Test-Path -LiteralPath $reflow -PathType Leaf) {
        $result = Invoke-Logged 'python' @($reflow, '.')
        if ($result.Code -ne 0) { Write-Host "check: comment reflow failed; see $log"; exit 2 }
        $tasks = if (($result.Output -join "`n") -match 'rewrapped [1-9]') { @('spotlessApply') } else { @() }
        if ($tasks) {
            $result = Invoke-Logged $gradle @('spotlessApply', '--console=plain')
            if ($result.Code -ne 0) { Write-Host "check: spotlessApply failed; see $log"; exit 2 }
        }
    }
    # No report from an earlier run may stand in for one this run did not write.
    Remove-Item -LiteralPath (Join-Path $root 'build/reports/check') -Recurse -Force -ErrorAction SilentlyContinue
    # The same compiler mode as the runner's Analyze, so neither invalidates the other's compiled classes.
    $result = Invoke-Logged $gradle @('modkitCheck', '-Pquality=nullaway', '--continue', '--console=plain')
    $arguments = @('-I', (Join-Path $root 'tools/check.py'), '--root', $root, '--log', $log, '--gradle-exit', "$($result.Code)")
    if ($UpdateBaseline) { $arguments += '--update-baseline' }
    & python @arguments
    exit $LASTEXITCODE
} finally {
    Pop-Location
}
