tag @s remove dr_armor_crew
tag @s remove dr_armor_target
tag @s remove dr_armor_glow
scoreboard players set #keep dr_def 0
execute if entity @s[type=dragonrise_reforge:t55a,nbt={ForgeData:{dr_tank_captured:1b}}] run scoreboard players set #keep dr_def 1
execute if entity @s[type=dragonrise_reforge:t55a] on passengers if entity @s[type=minecraft:player] run scoreboard players set #keep dr_def 1
tag @s remove dr_def_owned
tag @s remove dr_def_unit
scoreboard players reset @s dr_owner
execute if score #keep dr_def matches 0 run kill @s
