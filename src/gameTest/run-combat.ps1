# Run the Forge entity suite in a new, isolated flat world on each invocation.
[CmdletBinding()]
param(
    [ValidateSet('Default', 'Disabled', 'TankScript')]
    [string]$KubeJS = 'Default',
    # Each repeat adds one independent run of both 55-block approaches.
    [ValidateRange(0, 2147483647)]
    [int]$WallRepeats = 0,
    [switch]$Offline
)

$ErrorActionPreference = 'Stop'
Push-Location -LiteralPath (Join-Path $PSScriptRoot '../..')
try {
    $root = 'build/combat-tests'
    $dir = "$root/$KubeJS-$(Get-Date -Format yyyyMMdd-HHmmss-fff)"
    $log = "$dir.log"
    New-Item -ItemType Directory -Path $dir | Out-Null
    @('level-type=minecraft\:flat', 'generate-structures=false', 'level-seed=1225') |
        Set-Content -Encoding Ascii -LiteralPath "$dir/server.properties"

    $options = @("-PdrWallRepeats=$WallRepeats")
    if ($Offline) { $options += '--offline' }
    if ($KubeJS -eq 'Disabled') { $options += '-PdrKubeJS=false' }
    if ($KubeJS -eq 'TankScript') {
        $scripts = "$dir/kubejs/server_scripts"
        New-Item -ItemType Directory -Path $scripts | Out-Null
        Copy-Item -LiteralPath 'run/kubejs/server_scripts/dr_enemy_tanks.js' -Destination $scripts
    }
    @'
allprojects {
    layout.buildDirectory.set(file('build/combat-tests/compiled'))
    afterEvaluate {
        sourceSets.main.java.exclude { f ->
            f.file.name.endsWith('GameTests.java') && f.file.parentFile.name != 'entities'
        }
    }
    tasks.matching { it.name == 'runGameTestServer' }.configureEach {
        jvmArgs '-Xmx2500m', '-XX:ActiveProcessorCount=4'
        systemProperty 'dragonrise.wallRepeats', project.property('drWallRepeats')
    }
}
'@ | Set-Content -Encoding Ascii -LiteralPath "$dir/entities.gradle"

    Write-Host "Running entity GameTests. Log: $log"
    & .\gradlew.bat --no-parallel --max-workers=4 --console=plain --project-cache-dir "$root/cache" `
        -I "$dir/entities.gradle" "-PdrGameTestDir=$dir" @options runGameTestServer *> $log
    $status = $LASTEXITCODE
    Select-String -LiteralPath $log -Pattern '^Player (peek|cover gone)|^RIFLE |^FOOT |^TANK |^RAID |failed!|GAME TESTS COMPLETE|required tests|BUILD (FAILED|SUCCESSFUL)' |
        ForEach-Object { $_.Line }
    if ($status -ne 0 -or !(Select-String -LiteralPath $log -Pattern 'All [1-9][0-9]* required tests passed' -Quiet)) {
        Get-Content -LiteralPath $log -Tail 25
        throw "GameTest run failed. See $log"
    }
    # A successful Gradle invocation can still omit a class or run without the requested script.
    $scriptExpected = if ($KubeJS -eq 'TankScript') { 'true' } else { 'false' }
    $modExpected = if ($KubeJS -eq 'Disabled') { 'false' } else { 'true' }
    foreach ($line in @('Player peek: mode=Semi cycle=1', 'Player peek: mode=Auto cycle=2',
                        'Player cover gone: when=BEFORE_PEEK', 'Player cover gone: when=ON_SHOT',
                        'Player cover gone: when=AFTER_RETURN', 'Player cover gone: when=APPROACH',
                        'RIFLE d=12 pillar=false mode=Auto', 'RIFLE d=12 pillar=true mode=Auto',
                        'RIFLE CROSSING gap=4 d=12', 'RIFLE CROSSING gap=4 d=36',
                        'RIFLE CROSSING gap=5 d=36', 'RIFLE CROSSING gap=12 d=36',
                        'RAID CORNER frontFirst=true', 'RAID CORNER frontFirst=false',
                        'RAID EDGE occupiedAfterReservation=true',
                        'FOOT YARD', 'FOOT RIDGE', 'FOOT STREET', 'TANK YARD', 'TANK RIDGE', 'TANK STREET',
                        'TANK FLOORS', 'TANK CROSSING', 'TANK DISTANT', 'RAID FOOT', 'RAID WALL', 'RAID TANK',
                        "RAID SUPPLY script=$scriptExpected kubejs=$modExpected")) {
        if (!(Select-String -LiteralPath $log -Pattern ("^" + [regex]::Escape($line) + " ") -Quiet)) {
            throw "Missing expected result '$line'. See $log"
        }
    }
    foreach ($route in 'FOOT', 'WALL') {
        $count = @(Select-String -LiteralPath $log -Pattern "^RAID $route t=").Count
        if ($count -ne 1 + $WallRepeats) {
            throw "Expected $(1 + $WallRepeats) RAID $route runs, got $count. See $log"
        }
    }
} finally {
    Pop-Location
}
