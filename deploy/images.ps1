$ErrorActionPreference='Stop'
foreach($entry in @('java build/target','web html','model model')){
 $name,$dir=$entry.Split(' ')
 docker build -t "aitutor-demo-${name}:1" "delivery/$dir"
 if($LASTEXITCODE){throw $name}
}
docker build -t aitutor-demo-ai:1 -f delivery/ai.Dockerfile ai-service
if($LASTEXITCODE){throw 'ai'}
