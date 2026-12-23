scoreboard objectives add dr_s75 dummy
execute unless score #goal dr_s75 matches 1.. run scoreboard players set #goal dr_s75 100
scoreboard players add #score dr_s75 0
scoreboard players add #round dr_s75 0
scoreboard players add #left dr_s75 0
scoreboard players add #active dr_s75 0
scoreboard players add #won dr_s75 0
scoreboard players add #clear dr_s75 0
bossbar add dr_s75:area {"text":"区域解放度"}
bossbar set dr_s75:area color blue
bossbar set dr_s75:area style progress
function dr_s75:internal/update
