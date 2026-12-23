execute as @e[type=minecraft:slime,tag=dr_defense_idle,tag=dr_defense_site,distance=..12] at @s run function dr_defense:internal/start
execute as @e[type=minecraft:armor_stand,tag=dr_defense_trigger,tag=dr_defense_site,tag=!dr_defense_done,distance=..12] at @s unless score @s dr_seen = #clock dr_def run function dr_defense:internal/advance
