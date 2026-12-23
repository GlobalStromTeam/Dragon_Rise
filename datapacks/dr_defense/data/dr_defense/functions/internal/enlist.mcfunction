tag @s add dr_def_unit
tag @s add dr_def_owned
scoreboard players operation @s dr_owner = #id dr_owner
scoreboard players add #added dr_def 1
execute at @e[type=minecraft:armor_stand,tag=dr_def_current,distance=..96,limit=1] run dr ai attack @s @p[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..24]
