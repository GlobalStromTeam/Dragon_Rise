tag @s add dr_defense_trigger
tag @s add dr_defense_site
execute if score #armored dr_def matches 1 run tag @s add dr_def_armor
execute if score #infantry dr_def matches 1 run tag @s add dr_def_infantry
execute if score #mode dr_max matches 3 run tag @s add dr_def_3
execute if score #mode dr_max matches 6 run tag @s add dr_def_6
function dr_defense:internal/init
