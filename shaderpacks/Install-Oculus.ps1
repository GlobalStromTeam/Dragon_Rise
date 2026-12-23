# ForgeGradle development client only. Do not distribute the remapped JAR.
[CmdletBinding()]
param([string]$Cache = "$HOME/.gradle/caches")
$ErrorActionPreference = 'Stop'
$run = Join-Path (Split-Path $PSScriptRoot -Parent) 'run'
# https://modrinth.com/mod/oculus/version/iQ1SwGc3
$source = Join-Path $Cache 'modules-2/files-2.1/curse.maven/oculus-581495/6020952/984f774e71790deaec674c7587bd24e0711871b2/oculus-581495-6020952.jar'
$mapped = Join-Path $Cache 'forge_gradle/deobf_dependencies/curse/maven/oculus-581495/6020952_mapped_parchment_2023.08.20-1.20.1/oculus-581495-6020952_mapped_parchment_2023.08.20-1.20.1.jar'
if ((Get-FileHash $source -Algorithm SHA512).Hash -ne '1bb4ac77400d6684347988ed298a692c2cb15cf7923693607eb8739b171a20fef7412259e9e157111d9ce21779badab386029956f7d2283a9e611722a373e9d5') {
    throw 'Oculus 1.8.0 official artifact checksum mismatch'
}
$expected = 'BDB4DC39185C1B829D84EFA70D8A305990CA029E4C1ABA43AFE0FC5D08B6F632'
if ((Get-FileHash $mapped).Hash -ne $expected) { throw 'Unexpected ForgeGradle remap' }
$mods = Join-Path $run 'mods'
New-Item -ItemType Directory -Path $mods -Force | Out-Null
$target = Join-Path $mods 'oculus-1.8.0-dev.jar'
$other = Get-ChildItem $mods -File | Where-Object { $_.Name -match '^(iris|oculus).*jar$' -and $_.FullName -ne $target }
if ($other) { throw "Existing loader: $other" }
if (!(Test-Path $target)) { [IO.File]::Copy($mapped, $target, $false) }
if ((Get-FileHash $target).Hash -ne $expected) { throw 'Existing loader differs' }
