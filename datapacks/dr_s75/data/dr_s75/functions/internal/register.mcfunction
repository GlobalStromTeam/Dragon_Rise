tag @s add dr_s75_site
tag @s add dr_no_drop
scoreboard players operation @s dr_s75 = #round dr_s75
execute on passengers run tag @s add dr_s75_crew
execute on passengers run scoreboard players operation @s dr_s75 = #round dr_s75
scoreboard players add #left dr_s75 1
function dr_s75:status
