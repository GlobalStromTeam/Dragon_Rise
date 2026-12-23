tag @s add dr_def_watch
scoreboard players operation @s dr_owner = #watch dr_owner
execute store result storage dr_defense:state key int 1 run scoreboard players get @s dr_owner
data modify storage dr_defense:state live append from storage dr_defense:state key
