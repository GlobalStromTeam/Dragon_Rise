scoreboard players add #round dr_s75 1
scoreboard players set #active dr_s75 0
scoreboard players set #left dr_s75 0
scoreboard players set #clear dr_s75 0
scoreboard players set #score dr_s75 0
scoreboard players set #won dr_s75 0
function dr_s75:internal/update
tellraw @a {"text":"区域任务已重置","color":"yellow"}
