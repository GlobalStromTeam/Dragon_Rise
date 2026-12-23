scoreboard players reset @s dr_max
execute if entity @s[type=minecraft:armor_stand,tag=dr_defense_trigger] if score @s dr_owner matches 1.. run function dr_defense:internal/cleanup
scoreboard players reset @s dr_owner
scoreboard players reset @s dr_left
scoreboard players reset @s dr_total
scoreboard players reset @s dr_tank
scoreboard players reset @s dr_spawn
scoreboard players reset @s dr_wait
scoreboard players reset @s dr_last
scoreboard players reset @s dr_type
scoreboard players reset @s dr_ready
scoreboard players reset @s dr_def
scoreboard players reset @s dr_seen
tag @s remove dr_defense_site
tag @s remove dr_defense_idle
tag @s remove dr_defense_trigger
tag @s remove dr_defense_done
kill @s
