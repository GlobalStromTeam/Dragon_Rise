execute as @e[tag=dr_defense_site,distance=..16,sort=nearest,limit=1] at @s if entity @s[type=minecraft:armor_stand,tag=dr_defense_trigger] run function dr_defense:internal/reset
