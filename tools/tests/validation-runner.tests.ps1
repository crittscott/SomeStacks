#requires -Version 7.0
# Integration tests use isolated checkouts and a fake wrapper; no actual Gradle task is run.
[CmdletBinding()]
param()

$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path (Split-Path $PSScriptRoot)
. (Join-Path $projectRoot 'tools/validation.ps1')
$fixtureRoot = Join-Path $projectRoot ('tmp/validation-tests/' + [guid]::NewGuid().ToString('N'))
[void](New-Item -ItemType Directory -Path $fixtureRoot -Force)
# Format runs the reflow script found beside the checkout; every fixture shares this fake one.
@'
import json, pathlib
plan_path = pathlib.Path('.validation/plan.json')
plan = json.loads(plan_path.read_text(encoding='utf-8-sig')) if plan_path.exists() else {}
with open('.validation/reflow-calls.log', 'a') as calls:
    calls.write('reflow\n')
if plan.get('reflowFail'):
    raise SystemExit(4)
if plan.get('reflowChange'):
    example = pathlib.Path('common/src/main/java/Example.java')
    example.write_text(example.read_text() + '// rewrapped\n')
    print('rewrapped 1 paragraph(s)')
else:
    print('rewrapped 0 paragraph(s)')
'@ | Set-Content -LiteralPath (New-Item -ItemType File -Force -Path (Join-Path $fixtureRoot 'scripts/reflow-comments.py')).FullName -Encoding Ascii
$script:assertions = 0

function Assert-True {
    param([bool]$Condition, [string]$Message)
    $script:assertions++
    if (!$Condition) { throw "Assertion failed: $Message" }
}

function New-Case {
    param([string]$Name)
    $root = Join-Path $fixtureRoot $Name
    foreach ($directory in @('tools', 'gradle', 'common/src/main/java', '.validation', 'docs/javadoc')) {
        [void](New-Item -ItemType Directory -Path (Join-Path $root $directory) -Force)
    }
    Copy-Item -LiteralPath (Join-Path $projectRoot 'change.ps1') -Destination (Join-Path $root 'change.ps1')
    Copy-Item -LiteralPath (Join-Path $projectRoot 'tools/validation.ps1') -Destination (Join-Path $root 'tools/validation.ps1')
    Copy-Item -LiteralPath (Join-Path $projectRoot 'tools/diagnostics.py') -Destination (Join-Path $root 'tools/diagnostics.py')
    Copy-Item -LiteralPath (Join-Path $projectRoot 'tools/finding_baseline.py') -Destination (Join-Path $root 'tools/finding_baseline.py')
    Copy-Item -LiteralPath (Join-Path $projectRoot 'tools/assessment.py') -Destination (Join-Path $root 'tools/assessment.py')
    Copy-Item -LiteralPath (Join-Path $projectRoot 'tools/review_packet.py') -Destination (Join-Path $root 'tools/review_packet.py')
    Copy-Item -LiteralPath (Join-Path $projectRoot 'tools/build_preflight.py') -Destination (Join-Path $root 'tools/build_preflight.py')
    Copy-Item -LiteralPath (Join-Path $projectRoot 'tools/javadoc_audit.py') -Destination (Join-Path $root 'tools/javadoc_audit.py')
    Set-Content -LiteralPath (Join-Path $root 'gradle/platform.properties') -Value 'enabled_platforms = commonfixture'
    Set-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value 'class Example {}'
    Set-Content -LiteralPath (Join-Path $root 'review-Change.md') -Value "Verdict: Ready`nFixture source review."
    Set-Content -LiteralPath (Join-Path $root 'review-Analysis.md') -Value "Verdict: Accepted`nFixture diagnostic assessment."
    $wrapper = @'
@echo off
"@PWSH@" -NoProfile -NonInteractive -ExecutionPolicy Bypass -File "%~dp0fake.ps1" %*
exit /b %errorlevel%
'@
    $wrapper.Replace('@PWSH@', (Join-Path $PSHOME 'pwsh.exe')) |
        Set-Content -LiteralPath (Join-Path $root 'gradlew.bat') -Encoding Ascii
    @'
Add-Content -LiteralPath (Join-Path $PSScriptRoot '.validation/shell-calls.log') -Value $PSVersionTable.PSVersion.ToString()
$planPath = Join-Path $PSScriptRoot '.validation/plan.json'
$plan = if (Test-Path -LiteralPath $planPath) { Get-Content -LiteralPath $planPath -Raw | ConvertFrom-Json } else { $null }
if ($args -contains 'spotlessApply') {
    Add-Content -LiteralPath (Join-Path $PSScriptRoot '.validation/format-calls.log') -Value ($args -join ' ')
    if ($null -ne $plan -and $plan.formatFail) { exit 3 }
    Write-Output 'BUILD SUCCESSFUL'
    exit 0
}
$stage = if ($args -contains 'modkitCompile') { 'compile' } elseif ($args -contains 'analysisReview') { 'analysis' } elseif ($args -contains 'modkitChecks') { 'checks' } elseif ($args -contains 'modkitData') { 'data' } elseif ($args -contains 'modkitPackage') { 'package' } elseif ($args -contains 'runGameTestServer') { 'gametests' } elseif ($args -contains 'generateDocs') { 'docs' } else { 'jars' }
Add-Content -LiteralPath (Join-Path $PSScriptRoot '.validation/calls.log') -Value ($stage + ' ' + ($args -join ' '))
if ($args -contains '-PmodkitJavadocAudit=true') {
    Write-Output '> Task :common:javadoc'
    if ($null -ne $plan -and $plan.docsWarning) {
        Write-Output ((Join-Path $PSScriptRoot 'common/src/main/java/Example.java') + ':1: warning: no comment')
        Write-Output 'class Example {}'
        Write-Output '^'
        Write-Output '1 warning'
    }
    Write-Output '> Task :fabric:javadoc NO-SOURCE'
    Write-Output '> Task :fabric:gametestJavadoc NO-SOURCE'
}
if ($null -ne $plan -and $plan.noise) { 1..500 | ForEach-Object { Write-Output "ordinary output $_" } }
if ($null -ne $plan -and $plan.mutate -eq $stage) { Add-Content -LiteralPath (Join-Path $PSScriptRoot 'common/src/main/java/Example.java') -Value '// changed during execution' }
if ($null -ne $plan -and $plan.raw -and $stage -eq 'compile') { $plan.raw | ForEach-Object { Write-Output $_ } }
if ($null -ne $plan -and $plan.warnings -and $stage -eq 'compile') { $plan.warnings | ForEach-Object { Write-Output (Join-Path $PSScriptRoot $_) } }
if ($null -ne $plan -and $plan.pmd -and $stage -eq 'analysis') { Write-Output ('{0} PMD rule violations were found. See the report at: file:///{1}/build/reports/pmd/common/main.html' -f $plan.pmd, $PSScriptRoot.Replace('\', '/')) }
if ($stage -eq 'analysis' -and !($null -ne $plan -and $plan.missingManifest)) {
    $run = ($args | Where-Object { $_ -like '-PmodkitAnalysisRun=*' }) -replace '^-PmodkitAnalysisRun=', ''
    $reportDir = Join-Path $PSScriptRoot 'build/reports'
    [void](New-Item -ItemType Directory -Path $reportDir -Force)
    $reports = @()
    if ($null -ne $plan -and $plan.missingAnalyzerReport) {
        $reports += @{ tool = 'pmd'; task = ':common:pmdMain'; module = 'common'; sourceSet = 'main'
            required = $true; sourceCount = 1; path = 'build/reports/pmd/common/main.xml' }
    }
    @{ schema = 1; run = [string]$run; reports = $reports } | ConvertTo-Json -Depth 6 |
        Set-Content -LiteralPath (Join-Path $reportDir 'analysis-manifest.json') -Encoding UTF8
}
if ($stage -eq 'docs') { Set-Content -LiteralPath (Join-Path $PSScriptRoot 'docs/javadoc/index.html') -Value '<html>generated</html>' }
if ($null -ne $plan -and $plan.junit -and $stage -eq 'gametests') {
    $directory = Join-Path $PSScriptRoot 'commonfixture/build'
    [void](New-Item -ItemType Directory -Path $directory -Force)
    '<testsuite><testcase classname="Example" name="first"><failure message="state changed"/></testcase><testcase classname="Example" name="second"><error message="fixture missing"/></testcase></testsuite>' | Set-Content -LiteralPath (Join-Path $directory 'gametest-report.xml')
}
if ($null -ne $plan -and $plan.fail -eq $stage) {
    if (!$plan.unclassified) {
        Write-Output 'Example.java:12: error: first root cause'
        Write-Output 'Example.java:19: error: second root cause'
        Write-Output 'Example.java:19: error: second root cause'
        Write-Output 'warning: No processor claimed the fixture annotation'
        Write-Output 'error: standalone compiler failure'
        [Console]::Error.WriteLine('native stderr is retained')
    }
    exit 7
}
Write-Output 'BUILD SUCCESSFUL'
exit 0
'@ | Set-Content -LiteralPath (Join-Path $root 'fake.ps1') -Encoding UTF8
    return $root
}

function Invoke-Action {
    param([string]$Root, [string]$Action, [hashtable]$Options = @{}, [bool]$Success = $true)
    $failure = $null
    $output = & {
        try { Invoke-ChangeValidation -Root $Root -Action $Action @Options }
        catch { $script:actionFailure = $_.Exception.Message }
    } 6>&1 | Out-String
    $failure = $script:actionFailure
    $script:actionFailure = $null
    Assert-True (($null -eq $failure) -eq $Success) "$Action expected success=$Success; failure=$failure"
    return $output + $failure
}

function Read-State {
    param([string]$Root)
    return Get-Content -LiteralPath (Join-Path $Root '.validation/change.json') -Raw | ConvertFrom-Json
}

function Count-Lines {
    param([string]$Root, [string]$Name)
    $path = Join-Path $Root ('.validation/' + $Name)
    if (Test-Path -LiteralPath $path) { @(Get-Content -LiteralPath $path).Count } else { 0 }
}

function Calls {
    param([string]$Root)
    $path = Join-Path $Root '.validation/calls.log'
    if (Test-Path -LiteralPath $path) { Get-Content -LiteralPath $path }
}

function Prepare-Case {
    param([string]$Root)
    [void](Invoke-Action $Root Begin @{ Scope = 'fixture change'; Ownership = 'fixture source owner' })
    [void](Invoke-Action $Root Format)
    [void](Invoke-Action $Root Ready @{ Reviewer = 'independent fixture reviewer'; Report = 'review-Change.md' })
}

function Accept-Analysis {
    param([string]$Root)
    $draft = Join-Path $Root (Read-State $Root).analysis.decisions
    $data = Get-Content -LiteralPath $draft -Raw -Encoding UTF8 | ConvertFrom-Json
    foreach ($decision in $data.decisions) {
        $decision.disposition = 'retain'
        $decision.reason = 'The fixture diagnostic is deliberately retained for this workflow test.'
    }
    ConvertTo-Json -InputObject $data -Depth 8 | Set-Content -LiteralPath $draft -Encoding UTF8
    [void](Invoke-Action $Root Assess @{ Report = 'review-Analysis.md'; Reason = 'All fixture diagnostics assessed.' })
}

$root = New-Case 'success'
[void](Invoke-Action $root Analyze @{} $false)
[void](Invoke-Action $root Begin @{ Scope = 'fixture'; Ownership = 'existing owner' })
[void](Invoke-Action $root Analyze @{} $false)
[void](Invoke-Action $root Format)
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' })
[void](Invoke-Action $root Finish @{} $false)
$output = Invoke-Action $root Analyze
Assert-True (@(Calls $root).Count -eq 2) 'Analyze invokes exactly compile and analysis'
Assert-True ($output -match 'No diagnostic baseline') 'A change begun without a passing analysis says it has no baseline'
Assert-True (!(Test-Path -LiteralPath (Join-Path $root '.validation/analysis-baseline.json'))) 'A passing Analyze alone does not set the next baseline'
[void](Invoke-Action $root Analyze)
Assert-True (@(Calls $root).Count -eq 2) 'Successful identical analysis is reused'
[void](Invoke-Action $root Finish @{} $false)
Accept-Analysis $root
Assert-True (Test-Path -LiteralPath (Join-Path $root '.validation/analysis-baseline.json')) 'Assess sets the next change''s baseline'
[void](Invoke-Action $root Finish)
Assert-True (((Calls $root | ForEach-Object { ($_ -split ' ')[0] }) -join ',') -eq 'compile,analysis,checks,data,gametests,package,docs,jars') 'Stages execute in order'
Assert-True (@(Calls $root | Where-Object { $_ -notmatch '-Pquality=nullaway --continue --console=plain' }).Count -eq 0) 'Compiler mode is consistent'
Assert-True (@(Get-Content -LiteralPath (Join-Path $root '.validation/shell-calls.log') | Where-Object { $_ -ne $PSVersionTable.PSVersion.ToString() }).Count -eq 0) 'Every fake-wrapper child uses the same PowerShell 7 version as the test runner'
Assert-True (@(Calls $root | Where-Object { $_ -match '\bclean\b' }).Count -eq 0) 'Ordinary validation never cleans'
Assert-True ((Read-State $root).status -eq 'ready-for-manual-testing') 'Generated docs do not invalidate readiness'
[void](Invoke-Action $root Finish)
Assert-True (@(Calls $root).Count -eq 8) 'Completed validation is reused'
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// later source edit'
$output = Invoke-Action $root Status
Assert-True ($output -match 'State: review-required') 'Status reports current source review as stale'
[void](Invoke-Action $root Finish @{} $false)
Assert-True (@(Calls $root).Count -eq 8) 'Source edits reject stale validation'

$root = New-Case 'compiler failure'
Prepare-Case $root
'{"fail":"compile","noise":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
$output = Invoke-Action $root Analyze @{} $false
Assert-True (@(Calls $root).Count -eq 1) 'Compiler failure stops analysis'
Assert-True ($output.Length -lt 3000) 'Console output is bounded despite 500 log lines'
$stage = (Read-State $root).attempts[0].stages[0]
$diagnostics = @((Get-Content -LiteralPath $stage.diagnostics -Raw | ConvertFrom-Json) | ForEach-Object { $_ })
Assert-True ($diagnostics.Count -eq 4) 'All distinct errors and standalone diagnostics are indexed; repeated errors deduplicated'
Assert-True (@($diagnostics | Where-Object { $_.kind -eq 'warning' }).Count -eq 1) 'Standalone compiler warning is indexed'
Assert-True ((Get-Content -LiteralPath $stage.log -Raw) -match 'ordinary output 500') 'Full stdout is retained'
Assert-True ((Get-Content -LiteralPath $stage.log -Raw) -match 'native stderr is retained') 'Native stderr is retained'
[void](Invoke-Action $root Analyze @{} $false)
[void](Invoke-Action $root Begin @{ Scope = 'same change'; Ownership = 'same owner' } $false)
Assert-True (@(Calls $root).Count -eq 1) 'Neither retry nor new Begin bypasses the correction reason'
'{}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Analyze @{ Reason = 'Fixture dependency restored; both causes assessed.' })
Assert-True ((Read-State $root).attempts.Count -eq 2) 'Retry preserves failed attempt history'

$root = New-Case 'test failure'
Prepare-Case $root
[void](Invoke-Action $root Analyze)
Accept-Analysis $root
'{"junit":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Finish @{} $false)
Assert-True (@(Calls $root).Count -eq 5) 'Fresh JUnit failures stop docs and jars despite zero native exit'
$stage = (Read-State $root).attempts[-1].stages[-1]
$diagnostics = @((Get-Content -LiteralPath $stage.diagnostics -Raw | ConvertFrom-Json) | ForEach-Object { $_ })
Assert-True (@($diagnostics | Where-Object { $_.kind -eq 'test-failure' }).Count -eq 2) 'Both failed test names are retained'
'{}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Finish @{ Reason = 'Fixture state and missing fixture both corrected.' })
Assert-True ((Read-State $root).status -eq 'ready-for-manual-testing') 'Stale failure XML does not poison the corrected run'

$root = New-Case 'docs failure'
Prepare-Case $root
[void](Invoke-Action $root Analyze)
Accept-Analysis $root
'{"fail":"docs"}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Finish @{} $false)
Assert-True (@(Calls $root).Count -eq 7) 'Docs failure prevents jar collection'
'{}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Finish @{ Reason = 'Documentation output destination restored; inputs unchanged.' })
Assert-True (@(Calls $root | Where-Object { $_ -like 'gametests *' }).Count -eq 1) 'Same-input successful GameTests are reused after a docs failure'

$root = New-Case 'changing inputs'
Prepare-Case $root
'{"mutate":"compile"}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Analyze @{} $false)
Assert-True (@(Calls $root).Count -eq 1) 'Input mutation during a stage stops the pipeline'
Assert-True ($null -eq (Read-State $root).analysis) 'Changed inputs never receive an analysis receipt'
[void](Invoke-Action $root Analyze @{ Reason = 'Must still obtain review.' } $false)

$root = New-Case 'review and clean'
Prepare-Case $root
Add-Content -LiteralPath (Join-Path $root 'review-Change.md') -Value 'Revised reviewer evidence.'
[void](Invoke-Action $root Analyze @{} $false)
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' })
[void](Invoke-Action $root Analyze @{ Clean = $true } $false)
[void](Invoke-Action $root Analyze @{ Clean = $true; Reason = 'Explicit stale-output diagnostic.' })
Assert-True ((Calls $root)[0] -match '^compile clean modkitCompile ') 'Explicit Clean reaches only the requested compile stage'
Accept-Analysis $root
Add-Content -LiteralPath (Join-Path $root 'review-Analysis.md') -Value 'Changed disposition.'
$output = Invoke-Action $root Status
Assert-True ($output -match 'State: analysis-assessment-required') 'Status reports an edited diagnostic assessment as stale'
[void](Invoke-Action $root Finish @{} $false)
Set-Content -LiteralPath (Join-Path $root 'review-Change.md') -Value 'Verdict: Changes required'
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' } $false)

$root = New-Case 'format'
[void](Invoke-Action $root Format @{} $false)
[void](Invoke-Action $root Begin @{ Scope = 'fixture'; Ownership = 'existing owner' })
$output = Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' } $false
Assert-True ($output -match 'Run Format') 'Ready refuses inputs Format has not processed'
[void](Invoke-Action $root Format)
Assert-True ((Count-Lines $root 'format-calls.log') -eq 1 -and (Count-Lines $root 'reflow-calls.log') -eq 1) 'Format runs spotlessApply then the reflow once'
Assert-True (!(Read-State $root).format.reflowed) 'An unchanged reflow is recorded as such'
Assert-True ((Count-Lines $root 'calls.log') -eq 0) 'Format compiles nothing'
Assert-True ((Invoke-Action $root Status) -match 'Format: current') 'Status reports current formatting'
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// later edit'
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' } $false)
'{"reflowChange":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Format)
Assert-True ((Count-Lines $root 'format-calls.log') -eq 3) 'A reflow that changes files gets a second spotlessApply'
Assert-True ((Read-State $root).format.reflowed) 'A changing reflow is recorded as such'
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' })
'{"formatFail":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// another edit'
[void](Invoke-Action $root Format @{} $false)
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' } $false)
'{"reflowFail":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Format @{} $false)
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' } $false)
Assert-True ((Count-Lines $root 'calls.log') -eq 0) 'Failed formatting never reaches compilation'
'{}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
$state = Read-State $root
$state.PSObject.Properties.Remove('format')
$state.PSObject.Properties.Remove('diagnosticBaseline')
$state | ConvertTo-Json -Depth 16 | Set-Content -LiteralPath (Join-Path $root '.validation/change.json')
[void](Invoke-Action $root Format)
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' })
Assert-True ((Invoke-Action $root Status) -match 'Diagnostic baseline: none') 'A record begun before Format and baselines existed can still be formatted and reviewed'

Assert-True ((Get-DiagnosticKey 'C:\fix\Root' 'C:\fix\Root\common\A.java:5: warning: x') -eq 'common/A.java: warning: x') 'Keys drop the checkout root and Java line numbers'
Assert-True ((Get-DiagnosticKey 'C:\fix\Root' 'see file:///c:/fix/root/build/r.html') -eq 'see build/r.html') 'Keys drop file URLs to the checkout, whatever the case'

$root = New-Case 'baseline'
$baselineFile = Join-Path $root '.validation/analysis-baseline.json'
'{"pmd":67,"warnings":["common/src/main/java/A.java:5: warning: [Fixture] kept warning","common/src/main/java/B.java:7: warning: [Fixture] untouched warning"]}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
Prepare-Case $root
[void](Invoke-Action $root Analyze)
Accept-Analysis $root
[void](Invoke-Action $root Finish)
# Incremental: B.java is not recompiled; A.java gains a new warning and a second copy of a known one.
'{"pmd":68,"warnings":["common/src/main/java/A.java:9: warning: [Fixture] kept warning","common/src/main/java/A.java:3: warning: [Fixture] kept warning","common/src/main/java/A.java:2: warning: [Fixture] added warning"]}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// second change'
Prepare-Case $root
Assert-True ((Invoke-Action $root Status) -notmatch 'Diagnostic baseline: none') 'Begin records the accepted baseline'
$output = Invoke-Action $root Analyze
$compile = (Read-State $root).attempts[0].stages[0]
$novel = @((Get-Content -LiteralPath $compile.newDiagnostics -Raw | ConvertFrom-Json) | ForEach-Object { $_ })
Assert-True ($compile.newCount -eq 2 -and $novel.Count -eq 2) 'A new warning and a surplus copy of a known one are new'
Assert-True (@($novel | Where-Object { $_.message -match 'added warning' }).Count -eq 1) 'The added warning is reported'
Assert-True (@($novel | Where-Object { $_.message -match 'kept warning' }).Count -eq 1) 'A shifted known warning is not, its extra copy is'
$analysis = (Read-State $root).attempts[0].stages[1]
$pmd = @((Get-Content -LiteralPath $analysis.newDiagnostics -Raw | ConvertFrom-Json) | ForEach-Object { $_ })
Assert-True ($pmd.Count -eq 1 -and $pmd[0].message -match '^68 PMD') 'A changed PMD count is new'
Assert-True ($output -match '2 new versus baseline' -and $output -match 'NEW .*added warning') 'The console names new diagnostics'
Accept-Analysis $root
$merged = Get-Content -LiteralPath $baselineFile -Raw | ConvertFrom-Json
$keys = @($merged.stages.compile | ForEach-Object { $_.key + '=' + $_.count })
Assert-True ($keys -contains 'common/src/main/java/B.java: warning: [Fixture] untouched warning=1') 'A file the run did not recompile keeps its baseline entries'
Assert-True ($keys -contains 'common/src/main/java/A.java: warning: [Fixture] kept warning=2') 'A recompiled file takes the accepted counts'
Assert-True (@($merged.stages.analysis | Where-Object { $_.key -match '^67 PMD' }).Count -eq 0) 'A changed PMD total replaces the old one for the same report'
# A retry in the same change still compares with the baseline recorded at its Begin.
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// correction'
[void](Invoke-Action $root Format)
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' })
[void](Invoke-Action $root Analyze @{ Reason = 'Fixture correction batch.' })
Assert-True ((Read-State $root).attempts[-1].stages[0].newCount -eq 2) 'Retries compare with the Begin-time baseline'
$before = (Get-FileHash -LiteralPath $baselineFile).Hash
'{"fail":"compile"}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// broken'
[void](Invoke-Action $root Format)
[void](Invoke-Action $root Ready @{ Reviewer = 'reviewer'; Report = 'review-Change.md' })
[void](Invoke-Action $root Analyze @{ Reason = 'Fixture failure.' } $false)
Assert-True ((Get-FileHash -LiteralPath $baselineFile).Hash -eq $before) 'A failed Analyze leaves the baseline unchanged'

$root = New-Case 'template answers'
Prepare-Case $root
Assert-True ((Invoke-Action $root Status) -notmatch 'review-required') 'A freshly reviewed change is current'
Set-Content -LiteralPath (Join-Path $root '.copier-answers.yml') -Value '_commit: v2'
Assert-True ((Invoke-Action $root Status) -match 'State: review-required') 'A changed Copier answers file invalidates the review'

# Up-to-date work prints nothing; the baseline must not forget what it last printed.
$root = New-Case 'up to date'
$plan = Join-Path $root '.validation/plan.json'
$full = '{"pmd":67,"warnings":["common/src/main/java/A.java:5: warning: [Fixture] kept warning"],"raw":["warning: No processor claimed any of these annotations: /fixture.Anno"]}'
$full | Set-Content -LiteralPath $plan
Prepare-Case $root
[void](Invoke-Action $root Analyze)
Accept-Analysis $root
[void](Invoke-Action $root Finish)
'{}' | Set-Content -LiteralPath $plan
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// documentation-only change'
Prepare-Case $root
[void](Invoke-Action $root Analyze)
Accept-Analysis $root
[void](Invoke-Action $root Finish)
$kept = @((Get-Content -LiteralPath (Join-Path $root '.validation/analysis-baseline.json') -Raw | ConvertFrom-Json).stages.compile | ForEach-Object { $_.key })
Assert-True ($kept -contains 'warning: No processor claimed any of these annotations: /fixture.Anno') 'An up-to-date run keeps a no-file compiler warning'
$full | Set-Content -LiteralPath $plan
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// recompiling change'
Prepare-Case $root
[void](Invoke-Action $root Analyze)
$stages = (Read-State $root).attempts[0].stages
Assert-True ($stages[0].newCount -eq 0) 'Recompiling after an up-to-date run reports no stale compiler warning as new'
Assert-True ($stages[1].newCount -eq 0) 'A PMD total missing from an up-to-date run is not new when it returns'

$root = New-Case 'structured native exit'
Prepare-Case $root
[void](Invoke-Action $root Analyze)
Accept-Analysis $root
'{"junit":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Finish @{} $false)
$stage = (Read-State $root).attempts[-1].stages[-1]
$data = Get-Content -LiteralPath $stage.findings -Raw | ConvertFrom-Json
Assert-True ($stage.exitCode -ne 0 -and $data.nativeExitCode -eq 0 -and $data.failed) 'A structured test failure preserves the actual zero native exit'

$root = New-Case 'collector failure'
'SyntaxError on purpose !' | Set-Content -LiteralPath (Join-Path $root 'tools/diagnostics.py')
Prepare-Case $root
[void](Invoke-Action $root Analyze @{} $false)
$stage = (Read-State $root).attempts[-1].stages[-1]
$data = Get-Content -LiteralPath $stage.findings -Raw | ConvertFrom-Json
Assert-True ($data.failed -and $data.findings[0].kind -eq 'report-error') 'Collector failure has an explicit failed fallback artifact'
Assert-True (Test-Path -LiteralPath $stage.brief) 'Collector failure retains a compact brief'

$root = New-Case 'missing analyzer report'
Prepare-Case $root
'{"missingAnalyzerReport":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Analyze @{} $false)
$stage = (Read-State $root).attempts[-1].stages[-1]
Assert-True ((Read-State $root).status -eq 'corrections-required') 'Missing required report fails an otherwise successful native stage'
Assert-True (Test-Path -LiteralPath $stage.findings) 'Structured findings are attached to the stage receipt'
Assert-True ((Get-Content -LiteralPath $stage.brief -Raw) -match 'Required report is missing') 'Failure brief explains missing analyzer output'
Assert-True (@((Get-Content -LiteralPath $stage.diagnostics -Raw | ConvertFrom-Json) | Where-Object { $_.kind -eq 'report-error' }).Count -eq 1) 'Missing report is also explicit in the legacy index'

$root = New-Case 'missing analyzer manifest'
Prepare-Case $root
'{"missingManifest":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Analyze @{} $false)
Assert-True ((Read-State $root).attempts[-1].stages[-1].exitCode -ne 0) 'Missing manifest cannot look like clean analysis'

# Structured acceptance, Begin-time freezing and conservative same-file compiler coverage.
$root = New-Case 'structured finding baseline'
$structuredFile = Join-Path $root '.validation/finding-baseline.json'
'{"warnings":["common/src/main/java/Example.java:1: warning: [First] first warning","common/src/main/java/Example.java:1: warning: [Second] second warning"]}' |
    Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
Prepare-Case $root
[void](Invoke-Action $root Analyze)
Assert-True (!(Test-Path -LiteralPath $structuredFile)) 'Analyze cannot accept a structured baseline'
Accept-Analysis $root
$accepted = Get-Content -LiteralPath $structuredFile -Raw | ConvertFrom-Json
Assert-True ($accepted.schema -eq 1 -and @($accepted.stages.compile).Count -eq 2) 'Assess persists individual structured findings'
[void](Invoke-Action $root Analyze @{ Reason = 'Fixture retry checks the original frozen empty baseline.' })
Assert-True ((Read-State $root).attempts[-1].stages[0].findingCounts.new -eq 2) 'Assess does not replace this change''s frozen baseline'
Accept-Analysis $root
$expectedBaseline = (Read-State $root).analysis.attempt
[void](Invoke-Action $root Begin @{ Scope = 'next fixture change'; Ownership = 'same fixture owner'; Reason = 'Intentional fixture scope replacement.' })
Assert-True ((Read-State $root).findingBaseline.attempt -eq $expectedBaseline) 'Begin freezes the accepted structured baseline'
[void](Invoke-Action $root Format)
[void](Invoke-Action $root Ready @{ Reviewer = 'fixture reviewer'; Report = 'review-Change.md' })
'{"warnings":["common/src/main/java/Example.java:1: warning: [First] first warning"]}' |
    Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Analyze)
$compile = (Read-State $root).attempts[-1].stages[0]
Assert-True ($compile.findingCounts.known -eq 1 -and $compile.findingCounts.notObserved -eq 1) 'Another warning in the same file does not prove a sibling warning was resolved'
$queue = @(Get-Content -LiteralPath $compile.newFindings -Raw | ConvertFrom-Json | ForEach-Object { $_ })
Assert-True ($queue.Count -eq 0) 'Known findings do not enter the structured review queue'
Accept-Analysis $root
$accepted = Get-Content -LiteralPath $structuredFile -Raw | ConvertFrom-Json
Assert-True (@($accepted.stages.compile).Count -eq 2) 'Unobserved same-file compiler findings survive acceptance'
$legacy = Get-Content -LiteralPath (Join-Path $root '.validation/analysis-baseline.json') -Raw | ConvertFrom-Json
Assert-True (@($legacy.stages.compile | Where-Object { $_.key -match 'second warning' }).Count -eq 1) 'The compatibility compiler baseline also preserves the unobserved sibling'
$before = (Get-FileHash -LiteralPath $structuredFile).Hash
'{"missingManifest":true}' | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Analyze @{ Reason = 'Fixture verifies failed evidence cannot update acceptance.' } $false)
Assert-True ((Get-FileHash -LiteralPath $structuredFile).Hash -eq $before) 'Failed analysis leaves the accepted structured baseline unchanged'

# A text verdict cannot bypass per-finding decisions or evidence binding.
$root = New-Case 'structured assessment gate'
'{"warnings":["common/src/main/java/Example.java:1: warning: [Fixture] decision needed"]}' |
    Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
Prepare-Case $root
[void](Invoke-Action $root Analyze)
$record = Read-State $root
$draft = Join-Path $root $record.analysis.decisions
$data = Get-Content -LiteralPath $draft -Raw -Encoding UTF8 | ConvertFrom-Json
Assert-True (@($data.decisions).Count -eq 1 -and $data.decisions[0].disposition -eq 'pending') 'Analyze prepares exact pending decisions'
[void](Invoke-Action $root Assess @{ Report = 'review-Analysis.md'; Reason = 'A text verdict must not suffice.' } $false)
Assert-True (!(Test-Path -LiteralPath (Join-Path $root '.validation/finding-baseline.json'))) 'Incomplete decisions cannot approve a baseline'
Remove-Item -LiteralPath $draft
[void](Invoke-Action $root Assess @{ Reason = 'A missing draft is regenerated without another build.' } $false)
Assert-True (Test-Path -LiteralPath $draft) 'Missing decision drafts can be regenerated without rerunning Analyze'
Accept-Analysis $root
$record = Read-State $root
Assert-True ($null -ne $record.assessment.receipt -and $null -ne $record.assessment.decisions) 'Assess binds the generated report and structured decisions'
Assert-True ((Get-Content -LiteralPath (Join-Path $root 'review-Analysis.md') -Raw) -match 'Reason in plain English') 'The human report is generated from decisions'
$before = (Get-FileHash -LiteralPath (Join-Path $root '.validation/finding-baseline.json')).Hash
$data.decisions[0].disposition = 'fix-required'
$data.decisions[0].reason = 'This fixture now deliberately requests unresolved work.'
ConvertTo-Json -InputObject $data -Depth 8 | Set-Content -LiteralPath $draft -Encoding UTF8
Assert-True ((Invoke-Action $root Status) -match 'State: analysis-assessment-required') 'Editing accepted decisions invalidates the assessment'
[void](Invoke-Action $root Finish @{} $false)
[void](Invoke-Action $root Assess @{ Reason = 'Unresolved fixes block acceptance.' } $false)
Assert-True ((Get-FileHash -LiteralPath (Join-Path $root '.validation/finding-baseline.json')).Hash -eq $before) 'A blocking reassessment leaves the accepted baseline unchanged'
Accept-Analysis $root
$artifact = (Read-State $root).attempts[-1].stages[0].findings
Add-Content -LiteralPath $artifact -Value ' '
[void](Invoke-Action $root Finish @{} $false)
Assert-True ((Invoke-Action $root Status) -match 'State: analysis-assessment-required') 'Editing approved evidence invalidates Finish even when sources are unchanged'

# Packet-backed Ready, last-verdict semantics, and explicit legacy evidence recovery.
$root = New-Case 'review packet gate'
Prepare-Case $root
$record = Read-State $root
Assert-True ($null -ne $record.reviewBase -and $null -ne $record.review.packet -and $null -ne $record.review.reportSnapshot) 'Begin preserves bytes and Ready binds a packet plus immutable report'
Add-Content -LiteralPath (Join-Path $root 'review-Change.md') -Value "Verdict: Evidence needed"
[void](Invoke-Action $root Ready @{ Reviewer = 'fixture reviewer'; Report = 'review-Change.md' } $false)
Add-Content -LiteralPath (Join-Path $root 'review-Change.md') -Value "Verdict: Ready"
[void](Invoke-Action $root Ready @{ Reviewer = 'fixture reviewer'; Report = 'review-Change.md' })
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// correction'
[void](Invoke-Action $root Format)
$record = Read-State $root
$packet = Get-Content -LiteralPath (Join-Path $root $record.reviewPacket.path) -Raw | ConvertFrom-Json
Assert-True ($null -ne $packet.priorPacket -and $packet.deltaChanges.Count -eq 1) 'Correction packets compare with the exact previously reviewed source'
[void](Invoke-Action $root Ready @{ Reviewer = 'fixture reviewer'; Report = 'review-Change.md' })
$patch = Join-Path $root (@($packet.outputs | Where-Object { $_.path -like '*/change.patch' })[0].path)
[byte[]]$savedPatch = [IO.File]::ReadAllBytes($patch)
Add-Content -LiteralPath $patch -Value 'altered evidence'
Assert-True ((Invoke-Action $root Status) -match 'State: review-required') 'Changed packet bytes invalidate source approval'
[void](Invoke-Action $root Analyze @{} $false)
Assert-True (@(Calls $root).Count -eq 0) 'A stale packet blocks Gradle before it starts'
[IO.File]::WriteAllBytes($patch, $savedPatch)

$root = New-Case 'legacy missing before bytes'
[void](Invoke-Action $root Begin @{ Scope = 'fixture'; Ownership = 'fixture owner' })
$source = Join-Path $root 'common/src/main/java/Example.java'
[byte[]]$original = [IO.File]::ReadAllBytes($source)
$sourceHash = (Get-FileHash -LiteralPath $source).Hash
# Simulate an older record with hashes only and no captured source object.
$state = Read-State $root; $state.PSObject.Properties.Remove('reviewBase'); Save-ValidationRecord $root $state
Remove-Item -LiteralPath (Join-Path $root ('.validation/review-objects/' + $sourceHash))
Add-Content -LiteralPath $source -Value '// edited before any packet capture'
[void](Invoke-Action $root Format)
[void](Invoke-Action $root Ready @{ Reviewer = 'fixture reviewer'; Report = 'review-Change.md' } $false)
$beforeDir = Join-Path $root '.validation/import-before'
$beforeFile = Join-Path $beforeDir 'common/src/main/java/Example.java'
[void](New-Item -ItemType Directory -Path (Split-Path $beforeFile) -Force)
[IO.File]::WriteAllBytes($beforeFile, $original)
[void](Invoke-Action $root ReviewPacket @{ BeforeDirectory = @($beforeDir) })
[void](Invoke-Action $root Ready @{ Reviewer = 'fixture reviewer'; Report = 'review-Change.md' })
Assert-True ((Invoke-Action $root Status) -notmatch 'State: review-required') 'Verified original bytes recover a legacy packet without resetting the change'

# Stage 5 preserves Analyze while isolating data and archive failures.
foreach ($failedStage in @('data', 'package')) {
    $root = New-Case ($failedStage + ' isolation')
    Prepare-Case $root
    [void](Invoke-Action $root Analyze)
    Accept-Analysis $root
    $analysisAttempt = (Read-State $root).analysis.attempt
    @{ fail = $failedStage } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
    [void](Invoke-Action $root Finish @{} $false)
    Assert-True ((Read-State $root).analysis.attempt -eq $analysisAttempt) 'Finish failure preserves successful compiler and analyzer evidence'
    Assert-True (@(Calls $root | Where-Object { $_ -like 'docs *' -or $_ -like 'jars *' }).Count -eq 0) 'No docs or collection after a data/package failure'
    if ($failedStage -eq 'data') {
        Assert-True (@(Calls $root | Where-Object { $_ -like 'gametests *' -or $_ -like 'package *' }).Count -eq 0) 'Data failure prevents dependent stages'
    }
    Remove-Item -LiteralPath (Join-Path $root '.validation/plan.json')
    [void](Invoke-Action $root Finish @{ Reason = 'Fixture prerequisite restored; same-input passed stages remain valid.' })
    Assert-True (@(Calls $root | Where-Object { $_ -like 'compile *' -or $_ -like 'analysis *' }).Count -eq 2) 'Finish retry does not rerun independent Analyze stages'
}
$root = New-Case 'known package preflight'
[void](New-Item -ItemType Directory -Path (Join-Path $root 'forge/src/main/resources/META-INF') -Force)
[void](New-Item -ItemType Directory -Path (Join-Path $root 'common/src/main/resources') -Force)
Set-Content -LiteralPath (Join-Path $root 'gradle/platform.properties') -Value 'enabled_platforms = forge'
Set-Content -LiteralPath (Join-Path $root 'common/src/main/resources/testmod.accesswidener') -Value 'accessWidener v2 named'
Set-Content -LiteralPath (Join-Path $root 'forge/src/main/resources/META-INF/accesstransformer.cfg') -Value '# fixture supplied rules'
Set-Content -LiteralPath (Join-Path $root 'forge/build.gradle') -Value "if (loom.accessWidenerPath.isPresent()) { loom.getForge().convertAccessWideners(tasks.named('shadowJar'), 'testmod.accesswidener') }"
Prepare-Case $root
$output = Invoke-Action $root Analyze
Assert-True ($output -match 'BLOCK package:') 'Analyze reports the known packaging prerequisite'
Assert-True (@(Calls $root).Count -eq 2) 'A package-only preflight blocker permits compilation and analysis'
Accept-Analysis $root
[void](Invoke-Action $root Finish @{} $false)
Assert-True (@(Calls $root).Count -eq 2) 'Known package preflight blocks Finish before any Gradle launch'
Assert-True ($null -ne (Read-State $root).analysis) 'Preflight blocker preserves Analyze evidence'

$root = New-Case 'separate Javadoc cleanup'
Set-Content -LiteralPath (Join-Path $root 'gradle/platform.properties') -Value 'enabled_platforms = fabric'
[void](Invoke-Action $root Javadoc @{} $false)
[void](Invoke-Action $root Begin @{ Scope = 'Fix all Javadocs'; Ownership = 'Fixture source owns documentation.' })
$before = Get-Content -LiteralPath (Join-Path $root '.validation/change.json') -Raw
[void](Invoke-Action $root Javadoc)
[void](Invoke-Action $root JavadocCheck)
Assert-True ((Get-Content -LiteralPath (Join-Path $root '.validation/change.json') -Raw) -eq $before) 'Javadoc actions grant no source review, assessment or Finish approval'
$call = @(Calls $root)[0]
Assert-True ($call -match '-PmodkitJavadocAudit=true' -and $call -match '--no-parallel' -and $call -match '--no-build-cache') 'Audit requests uncapped, serial, fresh docs only'
Assert-True (@(Calls $root).Count -eq 1) 'JavadocCheck launches no Gradle'
@{ docsWarning = $true } | ConvertTo-Json | Set-Content -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Javadoc @{} $false)
[void](Invoke-Action $root Javadoc @{ Reason = 'Fixture hypothesis: document missing comment.' })
[void](Invoke-Action $root JavadocCheck @{} $false)
Remove-Item -LiteralPath (Join-Path $root '.validation/plan.json')
[void](Invoke-Action $root Javadoc @{ Reason = 'Fixture correction: comment restored.' })
Add-Content -LiteralPath (Join-Path $root 'common/src/main/java/Example.java') -Value '// documentation edit'
[void](Invoke-Action $root JavadocCheck @{} $false)
[void](Invoke-Action $root Finish @{} $false)
Assert-True ($null -eq (Read-State $root).analysis) 'Documentation completion cannot bypass ordinary Finish gates'

# A failed assertion throws before this point and leaves its fixtures for inspection.
Remove-Item -LiteralPath $fixtureRoot -Recurse -Force
$parent = Split-Path $fixtureRoot
if (!(Get-ChildItem -LiteralPath $parent -Force)) { Remove-Item -LiteralPath $parent }
Write-Output ("PASS {0} assertions; fake Gradle only." -f $script:assertions)
exit 0
