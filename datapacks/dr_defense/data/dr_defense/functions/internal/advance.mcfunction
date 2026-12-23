scoreboard players operation @s dr_seen = #clock dr_def
execute unless score @s dr_owner matches 1.. run function dr_defense:internal/init
execute if score @s dr_def matches 0 run scoreboard players set @s dr_ready 0
scoreboard players operation #id dr_owner = @s dr_owner
scoreboard players set #live dr_def 0
execute unless entity @s[tag=dr_def_armor] run execute as @e[tag=dr_def_unit,distance=..96] if score @s dr_owner = #id dr_owner run scoreboard players add #live dr_def 1
execute if entity @s[tag=dr_def_armor] run execute as @e[tag=dr_armor_target,distance=..96] if score @s dr_owner = #id dr_owner run scoreboard players add #live dr_def 1
scoreboard players operation #remaining dr_def = @s dr_left
scoreboard players operation #remaining dr_def += #live dr_def
execute if score #remaining dr_def matches 0 unless score @s dr_ready matches 1.. run function dr_defense:internal/next
execute if score @s dr_ready matches 1.. if score #clock dr_def >= @s dr_ready run function dr_defense:internal/begin
execute if score @s dr_ready matches 1.. run function dr_defense:internal/countdown
execute unless entity @s[tag=dr_defense_done] unless score @s dr_ready matches 1.. run function dr_defense:internal/fight
