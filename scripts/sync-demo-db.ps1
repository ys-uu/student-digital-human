$ErrorActionPreference = 'Stop'

$repoRoot = Split-Path -Parent $PSScriptRoot
$composeFile = Join-Path $repoRoot 'docker-compose.demo.yml'
$compose = @('compose', '--project-name', 'aitutor-team-demo', '--file', $composeFile)
$dbPassword = 'aitutor-demo-local'
$syncLock = [System.Threading.Mutex]::new($false, 'aitutor-team-demo-sync')
$lockHeld = $false

try {
    try {
        $lockHeld = $syncLock.WaitOne(0)
    } catch [System.Threading.AbandonedMutexException] {
        $lockHeld = $true
    }
    if (-not $lockHeld) {
        throw 'Demo database sync is already running.'
    }

    Write-Host 'Rebuilding the Docker demo databases from the repository fixtures...'
    & docker @compose up -d --force-recreate --renew-anon-volumes --wait --wait-timeout 180
    if ($LASTEXITCODE -ne 0) {
        throw 'Demo containers failed to start. See the Docker Compose output above.'
    }

    $query = @'
SELECT CONCAT_WS('|', pc.id, c.teacher_id, s.id, pc.last_message_id,
    UNIX_TIMESTAMP(pc.last_message_at), REPLACE(TO_BASE64(pc.last_message_preview), CHAR(10), ''))
FROM private_conversation pc
JOIN course_catalog cc ON cc.course_code = 'CS101'
JOIN course c ON c.catalog_id = cc.id
JOIN class_info ci ON ci.id = c.class_id AND ci.class_code = 'SE2401'
JOIN sys_user s ON s.user_no = 'S2024001'
WHERE pc.conversation_no = 'DEMO-CS101-CHAT'
  AND pc.user_a_id = LEAST(c.teacher_id, s.id)
  AND pc.user_b_id = GREATEST(c.teacher_id, s.id);
'@

    $message = & docker @compose exec -T -e "MYSQL_PWD=$dbPassword" mysql mysql `
        --user=aitutor_demo --batch --raw --skip-column-names --database=ai_tutor --execute $query
    if ($LASTEXITCODE -ne 0 -or $message -isnot [string] -or
        $message -notmatch '^(?:[1-9]\d*\|){5}[A-Za-z0-9+/]+={0,2}$') {
        throw 'The expected MySQL demo conversation and message metadata were not found.'
    }

    & docker @compose exec -T -e "DEMO_MESSAGE=$message" mongo mongosh --quiet `
        --username aitutor_demo --password $dbPassword --authenticationDatabase admin `
        --file /demo/seed-private-message.js
    if ($LASTEXITCODE -ne 0) {
        throw 'MongoDB demo message import failed. Run this command again to rebuild both demo databases.'
    }

    Write-Host 'Demo data ready. Restart the backend with the dev,demo-db Spring profiles.'
} finally {
    if ($lockHeld) {
        $syncLock.ReleaseMutex()
    }
    $syncLock.Dispose()
}
