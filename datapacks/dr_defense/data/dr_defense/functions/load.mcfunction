execute unless data storage dr_defense:state installed run function dr_defense:internal/setup
execute unless data storage dr_defense:state waves run function dr_defense:internal/setup_waves
scoreboard players set #previous dr_def 8
scoreboard players add #clock dr_def 0
scoreboard players set #delay dr_def 0
scoreboard players set #sweep dr_def 0
scoreboard players set #prep dr_def 120
scoreboard players set #base dr_def 5
scoreboard players set #ring dr_def 48
scoreboard players set #roles dr_def 8
execute as @e[type=minecraft:armor_stand,tag=dr_defense_site,tag=dr_defense_trigger,tag=!dr_def_glow] run function dr_defense:internal/label
execute unless data storage dr_defense:state modes run scoreboard objectives add dr_max dummy
data modify storage dr_defense:state modes set value 1b
execute unless data storage dr_defense:state live run data modify storage dr_defense:state live set value []
function dr_defense:internal/watch
