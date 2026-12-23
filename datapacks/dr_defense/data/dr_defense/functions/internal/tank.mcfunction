tag @s add dr_def_owned
scoreboard players operation @s dr_owner = #id dr_owner
dr vehicle crew @s terrorist
execute on passengers run function dr_defense:internal/crew
execute unless score #added dr_def matches 2 run function dr_defense:internal/retire
