# 仅在全部名额到场且只余一两名时续亮，不重复下达移动指令。
execute as @e[tag=dr_def_unit,distance=..96] if score @s dr_owner = #id dr_owner run effect give @s minecraft:glowing 2 0 true
