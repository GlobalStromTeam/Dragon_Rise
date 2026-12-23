execute unless score #goal dr_s75 matches 1.. run scoreboard players set #goal dr_s75 100
execute if score #score dr_s75 matches ..-1 run scoreboard players set #score dr_s75 0
scoreboard players operation #score dr_s75 < #goal dr_s75
execute if score #score dr_s75 < #goal dr_s75 run scoreboard players set #won dr_s75 0
execute store result bossbar dr_s75:area max run scoreboard players get #goal dr_s75
execute store result bossbar dr_s75:area value run scoreboard players get #score dr_s75
bossbar set dr_s75:area name [{"text":"区域解放度 "},{"score":{"name":"#score","objective":"dr_s75"}},"/",{"score":{"name":"#goal","objective":"dr_s75"}}]
execute if score #active dr_s75 matches 1 run bossbar set dr_s75:area players @a
execute if score #active dr_s75 matches 1 run bossbar set dr_s75:area visible true
execute if score #active dr_s75 matches 0 run bossbar set dr_s75:area visible false
execute if score #active dr_s75 matches 1 if score #won dr_s75 matches 0 if score #score dr_s75 = #goal dr_s75 run function dr_s75:internal/win
scoreboard players operation #shown dr_s75 = #score dr_s75
scoreboard players operation #max dr_s75 = #goal dr_s75
