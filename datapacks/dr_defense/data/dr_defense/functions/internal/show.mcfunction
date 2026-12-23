scoreboard players add #active dr_def 1
execute if score #active dr_def matches 1 run function dr_defense:internal/bar1
execute if score #active dr_def matches 2 run function dr_defense:internal/bar2
execute if score #active dr_def matches 3 run function dr_defense:internal/bar3
execute if score #active dr_def matches 4 run function dr_defense:internal/bar4
execute if score #active dr_def matches 5 run function dr_defense:internal/bar5
execute if score #active dr_def matches 6 run function dr_defense:internal/bar6
execute if score #active dr_def matches 7 run function dr_defense:internal/bar7
execute if score #active dr_def matches 8 run function dr_defense:internal/bar8
execute unless entity @s[tag=dr_def_armor] run execute if score #active dr_def matches 9.. unless score @s dr_ready matches 1.. run title @a[gamemode=!creative,gamemode=!spectator,distance=..24,nbt=!{Health:0.0f}] actionbar [{"text":"防守 · 第 "},{"score":{"name":"@s","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_max"}},{"text":" 波 · 剩余 "},{"score":{"name":"#remaining","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_total"}}]
execute if entity @s[tag=dr_def_armor] run execute if score #active dr_def matches 9.. unless score @s dr_ready matches 1.. run title @a[gamemode=!creative,gamemode=!spectator,distance=..24,nbt=!{Health:0.0f}] actionbar [{"text":"防守 · 第 "},{"score":{"name":"@s","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_max"}},{"text":" 波 · 剩余坦克 "},{"score":{"name":"#remaining","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_total"}}]
execute if score #active dr_def matches 9.. if score @s dr_ready matches 1.. if score #remaining dr_def matches 1.. run title @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..64] actionbar [{"text":"第 "},{"score":{"name":"#wave","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_max"}},{"text":" 波准备 · "},{"score":{"name":"#seconds","objective":"dr_def"}},{"text":" 秒"}]
execute if score #active dr_def matches 9.. if score @s dr_ready matches 1.. if score #remaining dr_def matches 0 run title @a[gamemode=!creative,gamemode=!spectator,nbt=!{Health:0.0f},distance=..64] actionbar [{"text":"第 "},{"score":{"name":"#wave","objective":"dr_def"}},{"text":"/"},{"score":{"name":"@s","objective":"dr_max"}},{"text":" 波 · 等待玩家回到防守圈"}]
