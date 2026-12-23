execute store result bossbar dr_defense:p1 max run scoreboard players get #goal dr_def
execute store result bossbar dr_defense:p1 value run scoreboard players get @s dr_def
bossbar set dr_defense:p1 players @a[gamemode=!creative,gamemode=!spectator,distance=..12,nbt=!{Health:0.0f}]
