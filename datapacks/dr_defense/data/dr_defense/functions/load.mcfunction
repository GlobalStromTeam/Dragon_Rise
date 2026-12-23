execute unless data storage dr_defense:state installed run function dr_defense:internal/setup
execute unless data storage dr_defense:state waves run function dr_defense:internal/setup_waves
scoreboard players set #previous dr_def 8
scoreboard players add #clock dr_def 0
scoreboard players set #delay dr_def 0
scoreboard players set #sweep dr_def 0
scoreboard players set #prep dr_def 240
scoreboard players set #step dr_def 12
scoreboard players set #ring dr_def 48
scoreboard players set #roles dr_def 8
