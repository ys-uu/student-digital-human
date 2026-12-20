#Requires -Version 7.4
param([string]$Maven='mvn.cmd',[string]$ModelContainer='aitutor-embedding')
$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/.."
if(Test-Path delivery){throw 'Move the previous delivery directory before a clean rebuild.'}
New-Item -ItemType Directory delivery/build,delivery/model,delivery/AiTutor | Out-Null
Copy-Item backend/pom.xml delivery/build
Copy-Item backend/src delivery/build -Recurse -Exclude application-dev.yaml
Copy-Item backend/src/main/resources/application-dev.example.yaml delivery/build/src/main/resources/application-container.yaml
& $Maven -f delivery/build/pom.xml '-Dmaven.test.skip=true' package
if($LASTEXITCODE){throw 'Maven failed'}
npm.cmd --prefix frontend run build -- --outDir ../delivery/html
if($LASTEXITCODE){throw 'Vite failed'}
docker exec $ModelContainer tar -C /app/.cache/huggingface -cf - hub/models--BAAI--bge-small-zh-v1.5 > delivery/model/model.tar
if($LASTEXITCODE){throw 'Missing BGE model'}
node deploy/prepare.cjs
if($LASTEXITCODE){throw 'Compose generation failed'}
& ./deploy/images.ps1
& ./deploy/export.ps1
