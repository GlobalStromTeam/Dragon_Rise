# 旧完成点也走这里，不重新结算，不经过人工终止。
scoreboard players set #winner dr_owner 0
execute if score @s dr_owner matches 1.. run scoreboard players operation #winner dr_owner = @s dr_owner
execute if score #winner dr_owner matches 1.. as @e[type=minecraft:marker,tag=dr_def_watch,distance=..1] if score @s dr_owner = #winner dr_owner run kill @s
execute if score #winner dr_owner matches 1.. run function dr_defense:internal/unregister
item replace entity @s armor.head with minecraft:air
function dr_defense:internal/delete
