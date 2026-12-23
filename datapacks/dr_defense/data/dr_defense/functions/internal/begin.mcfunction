scoreboard players set @s dr_ready 0
scoreboard players add @s dr_def 1
scoreboard players operation @s dr_total = @s dr_def
scoreboard players operation @s dr_total += #base dr_def
scoreboard players operation @s dr_total *= #players dr_def
scoreboard players operation @s dr_left = @s dr_total
scoreboard players operation #remaining dr_def = @s dr_total
scoreboard players set @s dr_wait 0
scoreboard players set @s dr_tank 0
execute if score @s dr_def matches 3 run scoreboard players set @s dr_tank 1
execute if score @s dr_def matches 5 run scoreboard players set @s dr_tank 1
execute if score @s dr_def matches 7 run scoreboard players set @s dr_tank 1
execute if score @s dr_def matches 9 run scoreboard players set @s dr_tank 1
# 仅开波时读取卓越前线驾驶席，多个驾驶员也只增加一辆。
scoreboard players set #driver dr_def 0
execute if score @s dr_tank matches 1 as @a[distance=..24,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},nbt={ForgeData:{SBWSeatIndex:0}}] on vehicle if entity @s[type=#dr_defense:tanks] run scoreboard players set #driver dr_def 1
scoreboard players operation @s dr_tank += #driver dr_def
tellraw @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..24] [{"text":"防守 · 第 ","color":"gold"},{"score":{"name":"@s","objective":"dr_def"}},{"text":" 波  敌军 "},{"score":{"name":"@s","objective":"dr_total"}},{"text":" 人"}]
