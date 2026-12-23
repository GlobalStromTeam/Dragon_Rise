# 仅在全部名额到场且只余一两名时续亮，不重复下达移动指令。
execute as @e[tag=dr_def_unit,distance=..96] if score @s dr_owner = #id dr_owner run effect give @s minecraft:glowing 2 0 true
execute if entity @s[tag=dr_def_armor] as @e[tag=dr_armor_target,distance=..96] if score @s dr_owner = #id dr_owner run tag @s add dr_armor_glow
