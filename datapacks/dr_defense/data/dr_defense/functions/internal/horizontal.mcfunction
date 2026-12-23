# 同维度玩家和候选点投影到同一高度。@s 为本次检测的临时标记。
execute at @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] positioned ~ 0 ~ if entity @s[distance=..60] run scoreboard players set #near dr_def 1
execute at @a[distance=0..,gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f}] positioned ~ 0 ~ unless entity @s[distance=50..] run scoreboard players set #close dr_def 1
kill @s
