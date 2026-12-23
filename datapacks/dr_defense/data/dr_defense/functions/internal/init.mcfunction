function dr_defense:internal/mode
function dr_defense:internal/label
scoreboard players add #next dr_owner 1
scoreboard players operation @s dr_owner = #next dr_owner
scoreboard players set @s dr_def 0
scoreboard players set @s dr_left 0
scoreboard players set @s dr_spawn 0
scoreboard players set @s dr_tank 0
scoreboard players set @s dr_wait 0
scoreboard players set @s dr_last 0
function dr_defense:internal/register
