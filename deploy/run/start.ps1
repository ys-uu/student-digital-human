param([switch]$Full,[switch]$NoBrowser)
$ErrorActionPreference='Stop'
Set-Location $PSScriptRoot
function Invoke-DockerChecked {
    & docker @args
    if ($LASTEXITCODE) { throw "Docker failed ($LASTEXITCODE)" }
}
$mode = if ($Full) { '完整版' } else { '基础版' }
Write-Host "AI 数字人助教 · $mode | 正在检查 Docker Desktop..." -ForegroundColor Cyan
Write-Host '请保持窗口打开，看到 Ready 才表示启动完成。如果标题栏出现「选择」，请按 Esc 退出选择模式。'
Invoke-DockerChecked info --format '{{.OSType}}'
if (!(Test-Path .env)) {
    $lines=foreach($key in 'JWT_SECRET','INTERNAL_TOKEN'){
        "$key=$([guid]::NewGuid().ToString('N'))$([guid]::NewGuid().ToString('N'))"
    }
    $lines | Set-Content .env -Encoding ascii
}
$dc=@('compose','-p','aitutor-show','-f','compose.yaml')
$parts=@('core')
if($Full){$dc+=@('--profile','ai'); $parts+='ai'}
if ($Full) {
    Write-Host '将依次导入 core.tar（核心服务）和 ai.tar（AI 扩展）。核心镜像加载完后还需等待 AI 镜像。' -ForegroundColor Yellow
}
for ($i=0; $i -lt $parts.Count; $i++) {
    $archive = "$($parts[$i]).tar"
    if (!(Test-Path -LiteralPath $archive -PathType Leaf)) { throw "缺少 $archive，请完整解压部署包。" }
    $size = '{0:N2}' -f ((Get-Item -LiteralPath $archive).Length / 1e9)
    $stage = "[镜像包 $($i+1)/$($parts.Count)] $archive"
    Write-Host "`n$stage 正在导入（$size GB）..." -ForegroundColor Cyan
    Write-Host '大镜像可能几分钟没有 Docker 输出。每 15 秒显示等待时间，请勿重复启动。'
    $timer = [Diagnostics.Stopwatch]::StartNew()
    $info = New-Object System.Diagnostics.ProcessStartInfo
    $info.FileName = 'docker.exe'
    $info.Arguments = "image load -i $archive"
    $info.WorkingDirectory = $PSScriptRoot
    $info.UseShellExecute = $false
    $proc = [Diagnostics.Process]::Start($info)
    try {
        while (!$proc.WaitForExit(15000)) {
            Write-Host "$stage 仍在等待 Docker 完成导入，已等待 $([int]$timer.Elapsed.TotalSeconds) 秒。" -ForegroundColor Yellow
        }
        if ($proc.ExitCode -ne 0) { throw "$archive 导入失败，退出码 $($proc.ExitCode)。请检查 Docker Desktop、磁盘空间和上方错误信息。" }
    } finally {
        $proc.Dispose()
    }
    Write-Host "$stage 导入完成，耗时 $([math]::Ceiling($timer.Elapsed.TotalSeconds)) 秒。" -ForegroundColor Green
}
Write-Host '本次所需镜像已全部导入，接下来启动容器并检查服务。' -ForegroundColor Green
if($Full){
    Write-Host '正在等待搜索服务、离线模型和向量数据库就绪，首次启动可能需要几分钟。' -ForegroundColor Cyan
    Invoke-DockerChecked @dc up -d --pull never --wait --wait-timeout 500 elasticsearch embedding qdrant
}
Write-Host '正在启动数据库、应用服务器和 Nginx，请等待健康检查完成。' -ForegroundColor Cyan
Invoke-DockerChecked @dc up -d --pull never --wait --wait-timeout 520
Invoke-DockerChecked @dc exec -T nginx nginx -t
Invoke-DockerChecked @dc ps
$url='http://127.0.0.1:18090/'
$response=Invoke-WebRequest -UseBasicParsing -Uri $url -UserAgent 'Mozilla/5.0'
if($response.Content -notmatch 'id="app"'){throw 'Missing Vue application'}
Write-Host "Ready $url"
if(!$NoBrowser){Start-Process $url}
