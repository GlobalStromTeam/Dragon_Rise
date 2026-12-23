scoreboard players operation @s dr_ready = #clock dr_def
scoreboard players operation @s dr_ready += #prep dr_def
tellraw @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..64] {"text":"准备时间 120 秒，可离圈补给。倒计时结束后需有人回到 12 格内才开战。","color":"aqua"}
