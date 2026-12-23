<#
Publishes a text file as a post, or registers an account.

    .\scripts\publish.ps1 -Api https://your-api.onrender.com -Email you@example.com -Register
    .\scripts\publish.ps1 -Api https://your-api.onrender.com -Email you@example.com -Title "My title" -File .\article.txt

The password is asked for and never stored.
#>
param(
    [Parameter(Mandatory)] [string] $Api,
    [Parameter(Mandatory)] [string] $Email,
    [string] $Title,
    [string] $File,
    [switch] $Register,
    [securestring] $Password
)

$ErrorActionPreference = 'Stop'
if (-not $Register -and -not ($Title -and $File)) { throw 'Give -Title and -File, or -Register.' }

$Api = $Api.TrimEnd('/')
if (-not $Password) { $Password = Read-Host 'Password' -AsSecureString }
$plain = [System.Net.NetworkCredential]::new('', $Password).Password
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession

function Send-Json($Path, $Body) {
    # The token changes after login, so get a new one each time.
    # A sleeping free server can take minutes to answer the first request.
    $csrf = Invoke-RestMethod "$Api/auth/csrf" -WebSession $session -TimeoutSec 300
    Invoke-RestMethod "$Api$Path" -Method Post -WebSession $session -TimeoutSec 60 `
        -ContentType 'application/json; charset=utf-8' `
        -Headers @{ $csrf.headerName = $csrf.token } `
        -Body ([System.Text.Encoding]::UTF8.GetBytes((ConvertTo-Json $Body)))
}

if ($Register) {
    Send-Json '/auth/register' @{ email = $Email; password = $plain }
    return
}

$content = [System.IO.File]::ReadAllText((Resolve-Path $File).Path)
Send-Json '/auth/login' @{ email = $Email; password = $plain } | Out-Null
$post = Send-Json '/posts' @{ title = $Title; content = $content }
"Published: $Api/posts/$($post.id)"
