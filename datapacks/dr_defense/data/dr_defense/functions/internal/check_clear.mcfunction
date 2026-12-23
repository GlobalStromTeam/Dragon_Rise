scoreboard players operation #id dr_owner = @s dr_owner
scoreboard players set #live dr_def 0
execute unless entity @s[tag=dr_def_armor] run execute as @e[tag=dr_def_unit,distance=..96] if score @s dr_owner = #id dr_owner run scoreboard players add #live dr_def 1
execute if entity @s[tag=dr_def_armor] run execute as @e[tag=dr_armor_target,distance=..96] if score @s dr_owner = #id dr_owner run scoreboard players add #live dr_def 1
execute if score #live dr_def matches 0 run function dr_defense:internal/next
execute if score @s dr_left matches 0 if score #live dr_def matches 1..2 run function dr_defense:internal/highlight
