scoreboard players operation #unit dr_owner = @s dr_owner
scoreboard players set #found dr_def 0
execute as @e[type=minecraft:armor_stand,tag=dr_defense_site,tag=dr_defense_trigger,tag=!dr_defense_done,distance=..96] if score @s dr_owner = #unit dr_owner run scoreboard players set #found dr_def 1
execute if score #found dr_def matches 0 run function dr_defense:internal/missing
