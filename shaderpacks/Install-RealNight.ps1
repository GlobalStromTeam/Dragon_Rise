# Forge 1.20.1 userdev only. Normal launchers should use CurseForge file 8656341 directly.
[CmdletBinding()]
param([string]$GradleCache='F:/DevCaches/gradle/caches', [string]$Java='java')
$ErrorActionPreference='Stop'
$root=Split-Path $PSScriptRoot -Parent
$mods=Join-Path $root 'run/mods'
$work=Join-Path $root ('build/realnight-'+[guid]::NewGuid())
$source=Join-Path $work 'realnight-1.0.2.jar'
$output=Join-Path $work 'realnight-1.0.2-dev.jar'
$map=Join-Path $root 'build/createSrgToMcp/output.srg'
$tool=Join-Path $GradleCache 'forge_gradle/maven_downloader/net/minecraftforge/renamer/2.0.4/renamer-2.0.4-all.jar'
$lib=Join-Path $GradleCache 'forge_gradle/minecraft_user_repo/net/minecraftforge/forge/1.20.1-47.4.0/forge-1.20.1-47.4.0-srg.jar'
foreach($path in $map,$tool,$lib){if(!(Test-Path -LiteralPath $path)){throw "Missing ForgeGradle input: $path"}}
New-Item -ItemType Directory -Path $work,$mods -Force | Out-Null
if(Get-ChildItem $mods -File -Filter '*realnight*.jar'){throw 'Real Night is already installed.'}
Invoke-WebRequest 'https://edge.forgecdn.net/files/8656/341/realnight-1.0.2.jar' -OutFile $source
if((Get-FileHash $source).Hash -ne 'F0C0EEE2C46A30BCC02F3748AFD908AE86BDA3059E9F089C9A775368161C7DAA'){throw 'Unexpected CurseForge file contents'}
& $Java -jar $tool --input $source --output $output --map $map --lib $lib
if($LASTEXITCODE){throw 'Forge remapping failed'}
[IO.File]::Copy($output,(Join-Path $mods 'realnight-1.0.2-dev.jar'),$false)
