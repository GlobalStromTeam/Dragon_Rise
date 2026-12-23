function dr_defense:internal/watch
scoreboard players set #delay dr_def 0
scoreboard players add #sweep dr_def 1
execute if score #sweep dr_def matches 10.. run function dr_defense:internal/sweep
execute as @e[tag=dr_armor_crew,tag=dr_def_owned] run function dr_defense:internal/check_seat
scoreboard players set #field dr_def 0
execute store result score #field dr_def if entity @e[tag=dr_def_unit]
scoreboard players set #players dr_def 0
execute in minecraft:overworld as @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] run scoreboard players add #players dr_def 1
execute in minecraft:the_nether as @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] run scoreboard players add #players dr_def 1
execute in minecraft:the_end as @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] run scoreboard players add #players dr_def 1
# 只查询生存、冒险玩家周围。多人相交时以盔甲架本刻时间戳去重。
scoreboard players add #clock dr_def 1
scoreboard players set #active dr_def 0
execute as @e[type=minecraft:armor_stand,tag=dr_defense_site,tag=dr_defense_trigger] unless score @s dr_max matches 1.. run function dr_defense:internal/mode
execute in minecraft:overworld as @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] at @s run function dr_defense:internal/near
execute in minecraft:the_nether as @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] at @s run function dr_defense:internal/near
execute in minecraft:the_end as @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] at @s run function dr_defense:internal/near
# 圈外补给仍按全局半秒时钟倒计时，已出齐的波次也检查最后一名敌人。
execute as @e[type=minecraft:armor_stand,tag=dr_defense_trigger,tag=dr_defense_site,tag=!dr_defense_done,scores={dr_left=0}] at @s unless score @s dr_seen = #clock dr_def run function dr_defense:internal/away
execute if score #previous dr_def matches 1.. unless score #active dr_def matches 1.. run bossbar set dr_defense:p1 players
execute if score #previous dr_def matches 2.. unless score #active dr_def matches 2.. run bossbar set dr_defense:p2 players
execute if score #previous dr_def matches 3.. unless score #active dr_def matches 3.. run bossbar set dr_defense:p3 players
execute if score #previous dr_def matches 4.. unless score #active dr_def matches 4.. run bossbar set dr_defense:p4 players
execute if score #previous dr_def matches 5.. unless score #active dr_def matches 5.. run bossbar set dr_defense:p5 players
execute if score #previous dr_def matches 6.. unless score #active dr_def matches 6.. run bossbar set dr_defense:p6 players
execute if score #previous dr_def matches 7.. unless score #active dr_def matches 7.. run bossbar set dr_defense:p7 players
execute if score #previous dr_def matches 8.. unless score #active dr_def matches 8.. run bossbar set dr_defense:p8 players
scoreboard players operation #previous dr_def = #active dr_def
