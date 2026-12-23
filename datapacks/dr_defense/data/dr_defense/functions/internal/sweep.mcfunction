scoreboard players set #sweep dr_def 0
execute as @e[tag=dr_def_owned] at @s run function dr_defense:internal/check_owner
