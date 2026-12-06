#requires -Version 7.0
[CmdletBinding()]
param(
    [ValidateSet('Begin', 'Format', 'Ready', 'Analyze', 'Assess', 'Finish', 'Status', 'ReviewPacket', 'Javadoc', 'JavadocCheck')]
    [string]$Action = 'Status',
    [string]$Scope,
    [string]$Ownership,
    [string]$Reviewer,
    [string]$Report,
    [string]$Decisions,
    [string]$ReviewPlan,
    [string[]]$BeforeDirectory,
    [string]$Reason,
    [switch]$Clean
)

$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'tools/validation.ps1')

try {
    Invoke-ChangeValidation -Root $PSScriptRoot -Action $Action -Scope $Scope -Ownership $Ownership `
        -Reviewer $Reviewer -Report $Report -Decisions $Decisions -ReviewPlan $ReviewPlan -BeforeDirectory $BeforeDirectory -Reason $Reason -Clean:$Clean
    exit 0
} catch {
    Write-Host ('FAIL  ' + $_.Exception.Message) -ForegroundColor Red
    exit 1
}
