execute if score #active dr_liberation matches 0 run tellraw @a {"text":"区域解放 · 未开启","color":"gray"}
execute if score #active dr_liberation matches 1 if score #won dr_liberation matches 0 run tellraw @a {"text":"区域解放 · 进行中","color":"aqua"}
execute if score #won dr_liberation matches 1 run tellraw @a {"text":"区域解放 · 已胜利","color":"gold"}
tellraw @a [{"text":"区域解放度 ","color":"aqua"},{"score":{"name":"#score","objective":"dr_liberation"}},"/",{"score":{"name":"#goal","objective":"dr_liberation"}}]
