<#
Publishes a Markdown file, corrects a published post, or registers an account.

    .\scripts\publish.ps1 -Email you@example.com -File .\articles\my-article.md
    .\scripts\publish.ps1 -Email you@example.com -File .\articles\my-article.md -Id 3
    .\scripts\publish.ps1 -Email you@example.com -Register

The file's first line is its title: "# My title". With -Id, the file replaces
that post. The password is asked for and never stored.
#>
param(
    [Parameter(Mandatory)] [string] $Email,
    [string] $File,
    [long] $Id,
    [switch] $Register,
    [string] $Api = 'https://blog-api-8704.onrender.com',
    [securestring] $Password
)

$ErrorActionPreference = 'Stop'
if (-not $Register -and -not $File) { throw 'Give -File, or -Register.' }

if ($File) {
    $text = [System.IO.File]::ReadAllText((Resolve-Path $File).Path).Replace("`r`n", "`n").Trim()
    if ($text -notmatch '^# +([^\n]+)\n+([\s\S]+)$') {
        throw "The first line of $File must be the title, such as: # My title"
    }
    $title = $Matches[1].Trim()
    $content = $Matches[2].Trim()
}

$Api = $Api.TrimEnd('/')
if (-not $Password) { $Password = Read-Host 'Password' -AsSecureString }
$plain = [System.Net.NetworkCredential]::new('', $Password).Password
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession

# A sleeping free server answers with errors or not at all until it has started.
$giveUpAt = (Get-Date).AddMinutes(5)
while ($true) {
    try {
        Invoke-RestMethod "$Api/actuator/health/liveness" -TimeoutSec 60 | Out-Null
        break
    } catch {
        if ((Get-Date) -gt $giveUpAt) { throw "The API at $Api does not answer: $($_.Exception.Message)" }
        Write-Host 'Waiting for the API to wake up...'
        Start-Sleep -Seconds 5
    }
}

function Send-Json($Method, $Path, $Body) {
    # The token changes after login, so get a new one each time.
    $csrf = Invoke-RestMethod "$Api/auth/csrf" -WebSession $session -TimeoutSec 60
    Invoke-RestMethod "$Api$Path" -Method $Method -WebSession $session -TimeoutSec 60 `
        -ContentType 'application/json; charset=utf-8' `
        -Headers @{ $csrf.headerName = $csrf.token } `
        -Body ([System.Text.Encoding]::UTF8.GetBytes((ConvertTo-Json $Body)))
}

if ($Register) {
    Send-Json Post '/auth/register' @{ email = $Email; password = $plain }
    return
}

Send-Json Post '/auth/login' @{ email = $Email; password = $plain } | Out-Null
$body = @{ title = $title; content = $content }
if ($Id) {
    $post = Send-Json Put "/posts/$Id" $body
    "Updated post $($post.id): $title"
} else {
    $post = Send-Json Post '/posts' $body
    "Published post $($post.id): $title"
}
