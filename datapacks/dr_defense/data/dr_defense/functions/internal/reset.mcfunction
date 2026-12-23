execute store success score #created dr_def summon minecraft:slime run function dr_defense:internal/idle
execute if score #created dr_def matches 1 run function dr_defense:internal/delete
