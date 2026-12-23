execute if score #clear dr_s75 matches 1 run tellraw @a {"text":"任务 S-75 已清空","color":"green"}
execute if score #clear dr_s75 matches 0 if score #left dr_s75 matches 0 run tellraw @a {"text":"任务 S-75 尚未布点","color":"gray"}
execute if score #left dr_s75 matches 1.. run tellraw @a [{"text":"任务 S-75 剩余 ","color":"aqua"},{"score":{"name":"#left","objective":"dr_s75"}}]
