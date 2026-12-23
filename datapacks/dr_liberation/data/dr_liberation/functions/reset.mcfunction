scoreboard players set #active dr_liberation 0
scoreboard players set #score dr_liberation 0
scoreboard players set #won dr_liberation 0
function dr_liberation:internal/update
tellraw @a {"text":"区域解放度已重置，任务已停止。S-75 布点保持不变。","color":"yellow"}
