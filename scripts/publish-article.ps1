<#
Run by "Publish article.cmd". Picks a Markdown file and publishes it. The first
time a file is published its post number is saved in articles\published.json, so
publishing the same file again corrects that post instead of adding a copy.
#>
param(
    [string] $File,
    [string] $Api = 'https://blog-api-8704.onrender.com',
    [string] $Settings = (Join-Path $env:APPDATA 'blog-api-publish'),
    [string] $Record,
    [securestring] $Password
)

$ErrorActionPreference = 'Stop'
$articles = Join-Path (Split-Path $PSScriptRoot) 'articles'
if (-not $Record) { $Record = Join-Path $articles 'published.json' }

if (-not $File) {
    Add-Type -AssemblyName System.Windows.Forms
    $dialog = New-Object System.Windows.Forms.OpenFileDialog
    $dialog.Title = 'Choose the article to publish'
    $dialog.Filter = 'Markdown (*.md)|*.md'
    $dialog.InitialDirectory = $articles
    if ($dialog.ShowDialog() -ne 'OK') { 'Nothing published.'; return }
    $File = $dialog.FileName
}
$name = Split-Path $File -Leaf

$published = @{}
if (Test-Path $Record) {
    (Get-Content $Record -Raw | ConvertFrom-Json).PSObject.Properties |
        ForEach-Object { $published[$_.Name] = [long] $_.Value }
}

# The email is kept outside the repository, which is public.
$emailFile = Join-Path $Settings 'email.txt'
if (Test-Path $emailFile) {
    $email = (Get-Content $emailFile -Raw).Trim()
} else {
    $email = (Read-Host 'Your blog email (asked only once)').Trim()
}

$options = @{ Email = $email; File = $File; Api = $Api }
if ($Password) { $options.Password = $Password }
if ($published.ContainsKey($name)) {
    $options.Id = $published[$name]
    Write-Host "$name will replace post $($options.Id). Close this window to cancel."
} else {
    Write-Host "$name will be published as a new post. Close this window to cancel."
}

$result = & (Join-Path $PSScriptRoot 'publish.ps1') @options
$result

# Reached only after a successful login.
New-Item -ItemType Directory -Force $Settings | Out-Null
Set-Content $emailFile $email -Encoding utf8
if ("$result" -match '^Published post (\d+):') {
    $published[$name] = [long] $Matches[1]
    $published | ConvertTo-Json | Set-Content $Record -Encoding utf8
}
'See it at https://hhaaon.github.io/personal-website/blog.html'
