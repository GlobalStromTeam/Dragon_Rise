execute if score #clear dr_s75 matches 0 run function dr_s75:internal/spawn
execute if score #clear dr_s75 matches 1 run tellraw @p {"text":"请先执行 /function dr_s75:reset 重置分目标","color":"yellow"}
kill @s
