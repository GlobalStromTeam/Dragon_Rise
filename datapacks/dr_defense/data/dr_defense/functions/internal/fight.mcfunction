execute unless score @s dr_last = #remaining dr_def run scoreboard players set @s dr_wait 0
scoreboard players operation @s dr_last = #remaining dr_def
scoreboard players add @s dr_wait 1
tag @s add dr_def_current
execute if score @s dr_left matches 1.. if score #live dr_def matches ..15 if score #field dr_def matches ..46 run function dr_defense:internal/attempt
execute if score @s dr_left matches 1.. if score #live dr_def matches ..15 if score #field dr_def matches ..46 run function dr_defense:internal/attempt
execute if score @s dr_left matches 0 if score #live dr_def matches 1..2 run function dr_defense:internal/highlight
execute if score @s dr_wait matches 40.. run function dr_defense:internal/hint
tag @s remove dr_def_current
function dr_defense:internal/show
