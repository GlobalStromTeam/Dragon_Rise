execute unless score #goal dr_liberation matches 1.. run scoreboard players set #goal dr_liberation 100
execute if score #score dr_liberation matches ..-1 run scoreboard players set #score dr_liberation 0
scoreboard players operation #score dr_liberation < #goal dr_liberation
execute if score #score dr_liberation < #goal dr_liberation run scoreboard players set #won dr_liberation 0
execute store result bossbar dr_liberation:area max run scoreboard players get #goal dr_liberation
execute store result bossbar dr_liberation:area value run scoreboard players get #score dr_liberation
bossbar set dr_liberation:area name [{"text":"区域解放度 "},{"score":{"name":"#score","objective":"dr_liberation"}},"/",{"score":{"name":"#goal","objective":"dr_liberation"}}]
execute if score #active dr_liberation matches 1 run bossbar set dr_liberation:area players @a
execute if score #active dr_liberation matches 1 run bossbar set dr_liberation:area visible true
execute if score #active dr_liberation matches 0 run bossbar set dr_liberation:area visible false
execute if score #active dr_liberation matches 1 if score #won dr_liberation matches 0 if score #score dr_liberation = #goal dr_liberation run function dr_liberation:internal/win
scoreboard players operation #shown dr_liberation = #score dr_liberation
scoreboard players operation #max dr_liberation = #goal dr_liberation
execute if score #score dr_s75 matches -2147483648.. run scoreboard players operation #score dr_s75 = #score dr_liberation
execute if score #goal dr_s75 matches -2147483648.. run scoreboard players operation #goal dr_s75 = #goal dr_liberation
