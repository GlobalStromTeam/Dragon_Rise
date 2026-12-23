scoreboard players set #near dr_def 0
scoreboard players set #close dr_def 0
execute positioned ~ 0 ~ summon minecraft:marker run function dr_defense:internal/horizontal
execute if score #near dr_def matches 1 if score #close dr_def matches 0 run function dr_defense:internal/candidate
