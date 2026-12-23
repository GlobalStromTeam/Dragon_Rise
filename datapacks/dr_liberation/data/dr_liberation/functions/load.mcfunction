scoreboard objectives add dr_liberation dummy
execute unless score #migrated dr_liberation matches 1 run function dr_liberation:internal/migrate
execute unless score #goal dr_liberation matches 1.. run scoreboard players set #goal dr_liberation 100
scoreboard players add #score dr_liberation 0
scoreboard players add #active dr_liberation 0
scoreboard players add #won dr_liberation 0
bossbar add dr_liberation:area {"text":"区域解放度"}
bossbar set dr_liberation:area color blue
bossbar set dr_liberation:area style progress
function dr_liberation:internal/update
