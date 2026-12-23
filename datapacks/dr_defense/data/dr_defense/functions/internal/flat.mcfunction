# 中心地面已在 attempt 检查，车体 5×7 范围内只检查四层净空。
scoreboard players set #safe dr_def 1
execute if score #safe dr_def matches 1 positioned ~ ~ ~-3 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~-2 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~-1 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~0 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~1 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~2 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 positioned ~ ~ ~3 run function dr_defense:internal/strip
execute if score #safe dr_def matches 1 summon dragonrise_reforge:t55a run function dr_defense:internal/tank
