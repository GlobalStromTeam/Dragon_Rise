function dr_defense:internal/mode
execute store success score #armored dr_def if entity @s[tag=dr_def_armor]
execute store success score #infantry dr_def if entity @s[tag=dr_def_infantry]
scoreboard players operation #mode dr_max = @s dr_max
execute store success score #created dr_def summon minecraft:armor_stand run function dr_defense:internal/stand
execute if score #created dr_def matches 1 run function dr_defense:internal/delete
