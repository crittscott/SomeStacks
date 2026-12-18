# Empties build/ and run/ in each version build (version/<version>/) and in each of its modules, without
# removing the directories, so the marks set by dropbox-ignore.ps1 survive. One PASS/FAIL line per version.
# A FAIL usually means a file is in use: stop any running game or Gradle daemon (`gradlew --stop` in that
# version) and run this again.
#
# Usage:
#   .\cleandevs.ps1                 all versions
#   .\cleandevs.ps1 1.20.1 26.3     only these
param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Only)

$ErrorActionPreference = 'Continue'
$versions = Join-Path $PSScriptRoot 'version'

function Clear-DirectoryContents([string]$path) {
    if (-not (Test-Path -LiteralPath $path -PathType Container)) { return $true }
    $ok = $true
    foreach ($item in Get-ChildItem -LiteralPath $path -Force) {
        try {
            Remove-Item -LiteralPath $item.FullName -Recurse -Force -ErrorAction Stop
        } catch {
            Write-Host ("      could not remove {0}: {1}" -f $item.FullName.Substring($PSScriptRoot.Length + 1), $_.Exception.Message)
            $ok = $false
        }
    }
    return $ok
}

$anyFailed = $false
foreach ($build in Get-ChildItem -LiteralPath $versions -Directory) {
    if ($Only -and ($Only -notcontains $build.Name)) { continue }
    if (-not (Test-Path -LiteralPath (Join-Path $build.FullName 'settings.gradle') -PathType Leaf)) { continue }

    $ok = Clear-DirectoryContents (Join-Path $build.FullName 'build')
    foreach ($module in Get-ChildItem -LiteralPath $build.FullName -Directory) {
        if (-not (Test-Path -LiteralPath (Join-Path $module.FullName 'build.gradle') -PathType Leaf)) { continue }
        if (-not (Clear-DirectoryContents (Join-Path $module.FullName 'build'))) { $ok = $false }
        if (-not (Clear-DirectoryContents (Join-Path $module.FullName 'run'))) { $ok = $false }
    }

    if ($ok) {
        Write-Host ("PASS  {0}" -f $build.Name) -ForegroundColor Green
    } else {
        Write-Host ("FAIL  {0}" -f $build.Name) -ForegroundColor Red
        $anyFailed = $true
    }
}

if ($anyFailed) { exit 1 }
exit 0
