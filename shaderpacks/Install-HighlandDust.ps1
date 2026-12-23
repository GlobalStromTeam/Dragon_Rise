# Package the local shader sources. Only select the pack when no prior configuration exists.
[CmdletBinding()]
param()
$ErrorActionPreference = 'Stop'
$run = Join-Path (Split-Path $PSScriptRoot -Parent) 'run'
$packs = Join-Path $run 'shaderpacks'
$cfg = Join-Path $run 'config/oculus.properties'
$name = 'HighlandDust-1.2.zip'
New-Item -ItemType Directory -Path $packs,(Split-Path $cfg -Parent) -Force | Out-Null
$target = Join-Path $packs $name
if (Test-Path $target) { throw "Move the existing pack to a backup first: $target" }
Add-Type -AssemblyName System.IO.Compression.FileSystem
[IO.Compression.ZipFile]::CreateFromDirectory((Join-Path $PSScriptRoot 'HighlandDust'), $target)
if (!(Test-Path $cfg)) {
    [IO.File]::WriteAllText($cfg, "enableShaders=true`nshaderPack=$name`n", [Text.Encoding]::ASCII)
} else {
    Write-Output "Existing Oculus config preserved. Select $name in Shader Packs."
}
