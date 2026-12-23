# 同场记录仍加载但已超出追踪距离则按脱离处理；记录也卸载时查询持久名单。
execute as @e[type=minecraft:marker,tag=dr_def_watch] if score @s dr_owner = #unit dr_owner run scoreboard players set #found dr_def -1
execute if score #found dr_def matches 0 run data modify storage dr_defense:state pending set from storage dr_defense:state live
execute if score #found dr_def matches 0 if data storage dr_defense:state pending[-1] run function dr_defense:internal/lookup
execute unless score #found dr_def matches 1 run function dr_defense:internal/retire
