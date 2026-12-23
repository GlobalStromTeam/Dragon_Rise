scoreboard players set #aboard dr_def 0
scoreboard players operation #rider dr_owner = @s dr_owner
execute on vehicle if entity @s[tag=dr_armor_target] if score @s dr_owner = #rider dr_owner run scoreboard players set #aboard dr_def 1
execute if score #aboard dr_def matches 0 run function dr_defense:internal/retire
