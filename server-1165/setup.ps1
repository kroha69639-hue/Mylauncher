$ErrorActionPreference = "Stop"
[Net.ServicePointManager]::SecurityProtocol = [Net.SecurityProtocolType]::Tls12
$a = Read-Host "Принимаете Minecraft EULA (https://aka.ms/MinecraftEULA)? (yes/no)"
if ($a -ne "yes") { Write-Host "Без согласия сервер не запустится."; exit 1 }
$ua = "MyWorld-setup/1.0 (https://docs.papermc.io)"
$builds = Invoke-RestMethod -UserAgent $ua -Uri "https://fill.papermc.io/v3/projects/paper/versions/1.16.5/builds"
$b = $builds | Sort-Object id -Descending | Select-Object -First 1
Invoke-WebRequest -UseBasicParsing -UserAgent $ua -Uri $b.downloads."server:default".url -OutFile "paper.jar"
Set-Content -Path "eula.txt" -Value "eula=true" -Encoding ASCII
