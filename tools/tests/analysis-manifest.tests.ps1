#requires -Version 7.0
# Exercises the actual Gradle report-plan task in a tiny Java fixture, with no Minecraft plugins.
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path (Split-Path $PSScriptRoot)
$root = Join-Path $projectRoot ('tmp/analysis-manifest-tests/' + [guid]::NewGuid().ToString('N'))
[void](New-Item -ItemType Directory -Path $root -Force)
foreach ($directory in @('common/src/main/java', 'common/src/gametest/java', 'fabric', 'config/pmd')) {
    [void](New-Item -ItemType Directory -Path (Join-Path $root $directory) -Force)
}
'<ruleset name="fixture" />' | Set-Content -LiteralPath (Join-Path $root 'config/pmd/trial.xml') -Encoding UTF8
"rootProject.name = 'analysis-fixture'`ninclude 'common', 'fabric'" |
    Set-Content -LiteralPath (Join-Path $root 'settings.gradle') -Encoding UTF8
'class Example {}' | Set-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java')
'class ExampleTest {}' | Set-Content -LiteralPath (Join-Path $root 'common/src/gametest/java/ExampleTest.java')
$analysisScript = (Join-Path $projectRoot 'gradle/code-analysis.gradle').Replace('\', '/')
@"
ext.pmd_version = '7.24.0'
ext.java_version = 25
ext.cpd_minimum_tokens = 100
subprojects {
    apply plugin: 'java'
    sourceSets {
        gametest { java.srcDir rootProject.file('common/src/gametest/java') }
    }
}
project(':common') { sourceSets.create('datagenLauncher') }
apply from: '$analysisScript'
"@ | Set-Content -LiteralPath (Join-Path $root 'build.gradle') -Encoding UTF8
$assertions = 0
function Assert-True {
    param([bool]$Condition, [string]$Message)
    $script:assertions++
    if (!$Condition) { throw "Assertion failed: $Message" }
}
$previousPmd = $null; $previousCpd = $null
foreach ($run in @('fixture-first', 'fixture-next')) {
    $log = Join-Path $root ($run + '.log')
    & (Join-Path $projectRoot 'gradlew.bat') -p $root analysisReportPlan "-PmodkitAnalysisRun=$run" --offline --console=plain *> $log
    if ($LASTEXITCODE -ne 0) { throw "Gradle report-plan fixture failed; see $log" }
    $manifest = Get-Content -LiteralPath (Join-Path $root 'build/reports/analysis-manifest.json') -Raw | ConvertFrom-Json
    Assert-True ($manifest.run -eq $run) 'Every invocation writes its current run ID'
    Assert-True ($manifest.schema -eq 1) 'Manifest schema is explicit'
    Assert-True (@($manifest.reports | Where-Object { $_.configuration -notmatch '^[a-f0-9]{64}$' }).Count -eq 0) 'Every report records its analyzer configuration fingerprint'
    Assert-True ($manifest.reports.Count -eq 11) 'All standard/custom source sets and four CPD passes are declared'
    $main = @($manifest.reports | Where-Object { $_.task -eq ':common:pmdMain' })
    Assert-True ($main.Count -eq 1 -and $main[0].required -and $main[0].sourceCount -eq 1) 'Main sources require their report'
    $cpdConfig = @($manifest.reports | Where-Object { $_.task -eq ':cpdProductionExact' })[0].configuration
    if ($null -ne $previousPmd) {
        Assert-True ($main[0].configuration -ne $previousPmd) 'Changing PMD rules invalidates its prior configuration'
        Assert-True ($cpdConfig -eq $previousCpd) 'PMD-only rule edits do not invalidate CPD configuration'
    }
    $previousPmd = $main[0].configuration; $previousCpd = $cpdConfig
    '<ruleset name="fixture-next" />' | Set-Content -LiteralPath (Join-Path $root 'config/pmd/trial.xml') -Encoding UTF8
    $empty = @($manifest.reports | Where-Object { $_.task -eq ':fabric:pmdMain' })
    Assert-True (!$empty[0].required -and $empty[0].sourceCount -eq 0) 'Empty sources declare no required report'
    $shared = @($manifest.reports | Where-Object { $_.tool -eq 'pmd' -and $_.sourceSet -eq 'gametest' })
    Assert-True ($shared.Count -eq 2 -and @($shared | Where-Object { $_.sourceCount -ne 1 }).Count -eq 0) 'Shared test sources have each loader context'
    Assert-True (@($manifest.reports | Where-Object { $_.tool -eq 'cpd' -and $_.required }).Count -eq 4) 'Positive production and test corpora require both CPD modes'
    Assert-True (@($manifest.reports | Where-Object { $_.path -match '^build/reports/' }).Count -eq 11) 'Manifest report paths are checkout-relative'
    Assert-True (!(Test-Path -LiteralPath (Join-Path $root 'common/build/classes'))) 'Planning does not compile Java'
    Assert-True (!(Test-Path -LiteralPath (Join-Path $root 'build/reports/pmd'))) 'Planning does not run analyzers'
}
# A failed assertion throws before this point and leaves its fixtures for inspection.
Remove-Item -LiteralPath $root -Recurse -Force
$parent = Split-Path $root
if (!(Get-ChildItem -LiteralPath $parent -Force)) { Remove-Item -LiteralPath $parent }
Write-Output ("PASS {0} assertions; report-plan task only." -f $assertions)
