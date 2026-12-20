@echo off
cd /d "%~dp0"
docker compose -p aitutor-show -f compose.yaml --profile ai stop
if errorlevel 1 pause
