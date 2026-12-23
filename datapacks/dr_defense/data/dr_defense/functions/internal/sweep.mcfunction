scoreboard players set #sweep dr_def 0
execute as @e[tag=dr_def_owned] at @s run function dr_defense:internal/check_owner
execute as @e[type=minecraft:armor_stand,tag=dr_defense_site,tag=dr_defense_trigger,tag=!dr_def_glow] run function dr_defense:internal/label
