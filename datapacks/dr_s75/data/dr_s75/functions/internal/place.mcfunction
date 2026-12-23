execute if score #clear dr_s75 matches 0 if score #won dr_s75 matches 0 run function dr_s75:internal/spawn
execute if score #clear dr_s75 matches 1 run tellraw @p {"text":"请先重置任务","color":"yellow"}
execute if score #clear dr_s75 matches 0 if score #won dr_s75 matches 1 run tellraw @p {"text":"请先重置任务","color":"yellow"}
kill @s
