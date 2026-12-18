# Marks the source tree's regenerable directories as ignored by Dropbox: .gradle/ and build/ in each
# version build (version/<version>/) and in each of its modules, plus run/ in each loader module.
# Missing directories are created first so the mark is in place before Gradle fills them.
#
# Dropbox keeps an ignore mark on the directory itself (an NTFS stream named com.dropbox.ignored), so it is
# lost if the directory is deleted. cleandevs.ps1 empties build/ and run/ rather than removing them; Gradle's
# own `clean` removes build/, so rerun this script after a `clean`, and after adding a version or module.
#
# Marking a directory that Dropbox has already synced removes it from dropbox.com and from other computers
# linked to this Dropbox, but leaves it on this computer.
#
# Usage:
#   .\dropbox-ignore.ps1          mark the directories
#   .\dropbox-ignore.ps1 -Undo    remove the marks, so Dropbox syncs the directories again
param([switch]$Undo)

$ErrorActionPreference = 'Stop'
$stream = 'com.dropbox.ignored'
$versions = Join-Path $PSScriptRoot 'version'

$targets = @(foreach ($build in Get-ChildItem -LiteralPath $versions -Directory) {
    if (-not (Test-Path -LiteralPath (Join-Path $build.FullName 'settings.gradle') -PathType Leaf)) { continue }

    Join-Path $build.FullName '.gradle'
    Join-Path $build.FullName 'build'

    foreach ($module in Get-ChildItem -LiteralPath $build.FullName -Directory) {
        if (-not (Test-Path -LiteralPath (Join-Path $module.FullName 'build.gradle') -PathType Leaf)) { continue }

        Join-Path $module.FullName '.gradle'
        Join-Path $module.FullName 'build'
        if ($module.Name -ne 'common') { Join-Path $module.FullName 'run' }
    }
})

foreach ($target in $targets) {
    $relative = $target.Substring($PSScriptRoot.Length + 1)
    if ($Undo) {
        if (Test-Path -LiteralPath $target -PathType Container) {
            Remove-Item -LiteralPath $target -Stream $stream -ErrorAction SilentlyContinue
            Write-Host "unmarked  $relative"
        }
    } else {
        if (-not (Test-Path -LiteralPath $target -PathType Container)) {
            New-Item -ItemType Directory -Path $target | Out-Null
        }
        Set-Content -LiteralPath $target -Stream $stream -Value 1
        Write-Host "ignored   $relative"
    }
}
