execute unless score @s dr_ready matches 1.. run bossbar set dr_defense:p8 name [{"text":"防守 · 第 "},{"score":{"name":"@s","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_max"}},{"text":" 波 · 剩余 "},{"score":{"name":"#remaining","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_total"}}]
execute unless score @s dr_ready matches 1.. run execute store result bossbar dr_defense:p8 max run scoreboard players get @s dr_total
execute unless score @s dr_ready matches 1.. run execute store result bossbar dr_defense:p8 value run scoreboard players get #remaining dr_def
execute unless score @s dr_ready matches 1.. run bossbar set dr_defense:p8 players @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..24]
execute if score @s dr_ready matches 1.. if score #remaining dr_def matches 1.. run bossbar set dr_defense:p8 name [{"text":"第 "},{"score":{"name":"#wave","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_max"}},{"text":" 波准备 · "},{"score":{"name":"#seconds","objective":"dr_def"}},{"text":" 秒"}]
execute if score @s dr_ready matches 1.. if score #remaining dr_def matches 0 run bossbar set dr_defense:p8 name [{"text":"第 "},{"score":{"name":"#wave","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_max"}},{"text":" 波 · 等待玩家回到防守圈"}]
execute if score @s dr_ready matches 1.. store result bossbar dr_defense:p8 max run scoreboard players get #prep dr_def
execute if score @s dr_ready matches 1.. store result bossbar dr_defense:p8 value run scoreboard players get #remaining dr_def
execute if score @s dr_ready matches 1.. run bossbar set dr_defense:p8 players @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..64]
