scoreboard players operation #wave dr_def = @s dr_def
scoreboard players add #wave dr_def 1
scoreboard players operation #remaining dr_def = @s dr_ready
scoreboard players operation #remaining dr_def -= #clock dr_def
execute if score #remaining dr_def matches ..0 run scoreboard players set #remaining dr_def 0
execute if score #remaining dr_def > #prep dr_def run scoreboard players operation #remaining dr_def = #prep dr_def
scoreboard players operation @s dr_ready = #clock dr_def
scoreboard players operation @s dr_ready += #remaining dr_def
scoreboard players operation #seconds dr_def = #remaining dr_def
scoreboard players add #seconds dr_def 1
scoreboard players set #two dr_def 2
scoreboard players operation #seconds dr_def /= #two dr_def
function dr_defense:internal/show
