@echo off
cd /d "%~dp0"
if not exist paper.jar powershell -NoProfile -ExecutionPolicy Bypass -File setup.ps1
if not exist paper.jar (pause & exit /b 1)
java -Xms1G -Xmx2G -DPaper.IgnoreJavaVersion=true -jar paper.jar nogui
pause
