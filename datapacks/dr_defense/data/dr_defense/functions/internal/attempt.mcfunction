execute store success score #armorSpawn dr_def if entity @s[tag=dr_def_armor]
scoreboard players set #added dr_def 0
execute positioned as @p[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..24] run function dr_defense:internal/offset
scoreboard players add @s dr_spawn 1
scoreboard players operation @s dr_spawn %= #ring dr_def
execute if score #armorSpawn dr_def matches 1 if score #added dr_def matches 2 run scoreboard players add #field dr_def 1
execute if score #armorSpawn dr_def matches 1 if score #added dr_def matches 2 run scoreboard players set #added dr_def 1
scoreboard players operation @s dr_left -= #added dr_def
scoreboard players operation #live dr_def += #added dr_def
execute if score #added dr_def matches 2 run scoreboard players remove @s dr_tank 1
scoreboard players operation #field dr_def += #added dr_def
