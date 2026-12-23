scoreboard players operation @s dr_type = @s dr_left
scoreboard players operation @s dr_type %= #roles dr_def
execute if score @s dr_type matches 0..2 summon dragonrise_reforge:terrorist run function dr_defense:internal/elite
execute if score @s dr_type matches 3..4 unless entity @e[type=dragonrise_reforge:terrorist_sniper,distance=..12] summon dragonrise_reforge:terrorist_sniper run function dr_defense:internal/enlist
execute if score @s dr_type matches 5..6 summon dragonrise_reforge:terrorist_anti_tank run function dr_defense:internal/enlist
execute if score @s dr_type matches 7 summon dragonrise_reforge:terrorist run function dr_defense:internal/enlist
