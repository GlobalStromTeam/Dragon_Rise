# 在失踪检测前完成胜利注销，给结束语音留一个完整扫描周期。
execute as @e[type=minecraft:armor_stand,tag=dr_defense_trigger,tag=dr_defense_site,tag=dr_defense_done] at @s run function dr_defense:internal/complete
# 仅在记录点所在区块可模拟时查验同位置的盔甲架。两者一同卸载时保持登记。
execute as @e[type=minecraft:armor_stand,tag=dr_defense_site,tag=dr_defense_trigger,tag=!dr_defense_done,tag=!dr_watched,scores={dr_owner=1..}] at @s run function dr_defense:internal/register
execute as @e[type=minecraft:marker,tag=dr_def_watch] at @s if loaded ~ ~ ~ run function dr_defense:internal/verify
