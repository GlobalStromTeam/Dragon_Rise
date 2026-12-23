execute unless data storage dr_defense:state installed run function dr_defense:internal/setup
# 默认 1200 刻 = 60 秒。改时长后 /reload。
scoreboard players set #goal dr_def 1200
scoreboard players set #previous dr_def 8
scoreboard players add #clock dr_def 0
