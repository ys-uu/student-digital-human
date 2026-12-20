$ErrorActionPreference='Stop'
$base='http://127.0.0.1:18090'
$agent='Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/130.0.0.0 Safari/537.36'
function Test-Endpoint($path,$options){
    Invoke-WebRequest -UseBasicParsing -Uri "$base$path" -UserAgent $agent @options
}
$page=Test-Endpoint '/' @{}
$asset=[regex]::Match($page.Content,'/assets/[^"]+\.js').Value
if(!$asset){throw 'Missing JS'}
$file=Test-Endpoint $asset @{}
if($file.Headers['X-Backend'] -or $file.Headers['Content-Type'] -notmatch 'javascript'){throw 'Static route failed'}
Write-Host "Static $asset HTTP $($file.StatusCode)"
$nodes=@()
foreach($name in 'S2024001','T20001','DEMO_ADMIN'){
    $body=@{username=$name;password='12345678';loginType=1}|ConvertTo-Json
    $login=Test-Endpoint '/api/v1/auth/login' @{Method='POST';ContentType='application/json';Body=$body}
    $json=$login.Content|ConvertFrom-Json
    if(!$json.data.accessToken){throw "$name $($json.code) $($json.message) $($json.msg)"}
    $me=Test-Endpoint '/api/v1/auth/me' @{Headers=@{Authorization="Bearer $($json.data.accessToken)"}}
    if(($me.Content|ConvertFrom-Json).code -ne 200){throw "me failed for $name"}
    $pair=@($login.Headers['X-Backend'])+@($me.Headers['X-Backend'])
    $nodes+=$pair
    Write-Host "$name login + me OK $pair"
    Start-Sleep -Seconds 2
}
if(@($nodes|Sort-Object -Unique).Count -lt 2){throw 'Only one backend observed'}
