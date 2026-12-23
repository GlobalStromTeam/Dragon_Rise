scoreboard players operation #purge dr_owner = @s dr_owner
execute as @e[tag=dr_def_owned] if score @s dr_owner = #purge dr_owner run function dr_defense:internal/retire
