scoreboard players set @s dr_wait 0
execute if score #live dr_def matches 0 run tellraw @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..24] {"text":"外围暂无安全落点，正在重试。请清理周边空地或重置防守点。","color":"yellow"}
execute as @e[tag=dr_def_unit,distance=..96] if score @s dr_owner = #id dr_owner run function dr_defense:internal/locate
execute if entity @s[tag=dr_def_armor] as @e[tag=dr_armor_target,distance=..96] if score @s dr_owner = #id dr_owner run tag @s add dr_armor_glow
