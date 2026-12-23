execute unless score @s dr_ready matches 1.. run function dr_defense:internal/check_clear
execute if score @s dr_ready matches 1.. if entity @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..64] run function dr_defense:internal/countdown
