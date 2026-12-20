$ErrorActionPreference='Stop'
Set-Location "$PSScriptRoot/../delivery"
Copy-Item compose.yaml,init AiTutor -Recurse -Force
Copy-Item ../deploy/run/* AiTutor -Force
$services=(Get-Content compose.yaml -Raw | ConvertFrom-Json).services.PSObject.Properties.Value
foreach($part in 'core','ai'){
 $images=$services | Where-Object {($_.profiles -contains 'ai') -eq ($part -eq 'ai')} | Select-Object -ExpandProperty image -Unique
 docker image save -o "AiTutor/$part.tar" @images
 if($LASTEXITCODE){throw "Export failed: $part"}
 Get-FileHash "AiTutor/$part.tar" | Select-Object Hash
}
