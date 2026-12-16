#Requires -Version 5.1
[CmdletBinding()]
param(
    [ValidatePattern('^hr_demo[0-9]*$')][string] $Database = 'hr_demo',
    [ValidateRange(1,65535)][int] $Port = 3306,
    [ValidateNotNullOrEmpty()][string] $User = 'root'
)

$ErrorActionPreference = 'Stop'
$repo = (Resolve-Path -LiteralPath (Join-Path $PSScriptRoot '../..')).Path
$keys = 'HR_DEMO_URL','HR_DEMO_USER','HR_DEMO_DB_PASSWORD','HR_DEMO_PASSWORD'
$original = @{}
foreach ($key in $keys) { $original[$key] = [Environment]::GetEnvironmentVariable($key, 'Process') }

function Read-HrDemoSecret([string] $Prompt) {
    $inputSecret = Read-Host -Prompt $Prompt -AsSecureString
    return [System.Net.NetworkCredential]::new('', $inputSecret).Password
}

Push-Location -LiteralPath $repo
try {
    if (!$env:HR_DEMO_DB_PASSWORD) { $env:HR_DEMO_DB_PASSWORD = Read-HrDemoSecret 'Local MySQL password' }
    if (!$env:HR_DEMO_PASSWORD) { $env:HR_DEMO_PASSWORD = Read-HrDemoSecret 'New demo login password (at least 12 characters)' }
    if ($env:HR_DEMO_PASSWORD.Length -lt 12) { throw 'Use a demo password with at least 12 characters.' }
    $env:HR_DEMO_USER = $User
    $env:HR_DEMO_URL = "jdbc:mysql://127.0.0.1:$Port/${Database}?createDatabaseIfNotExist=true&serverTimezone=Asia/Shanghai&useSSL=false&allowPublicKeyRetrieval=true"
    Write-Host "Preparing local demo database $Database on port $Port"
    & mvn -B -ntp '-Dtest=OrganizationDemoTest' test
    if ($LASTEXITCODE -ne 0) { throw 'Demo generation failed. Check the Maven output and choose a new empty schema.' }
    Write-Host "Created $Database. Demo accounts include developer, devlead, payroll, relations, shared and hr."
} finally {
    foreach ($key in $keys) { [Environment]::SetEnvironmentVariable($key, $original[$key], 'Process') }
    Pop-Location
}
