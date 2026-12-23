# 朝南车体 5×7，四层净空；整片不满足则换点。
scoreboard players set #safe dr_def 1
execute if score #safe dr_def matches 1 positioned ~ ~ ~-3 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~-2 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~-1 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~0 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~1 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~2 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~3 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 summon dragonrise_reforge:t55a run function dr_defense:internal/tank
