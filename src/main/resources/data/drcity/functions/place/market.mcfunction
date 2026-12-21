data modify storage drcity:sites ok set value 0b
execute as @s[type=minecraft:player] at @s if dimension minecraft:overworld if loaded ~-160 ~ ~-144 if loaded ~160 ~ ~144 if loaded ~-160 ~ ~144 if loaded ~160 ~ ~-144 store success storage drcity:sites ok byte 1 run place structure drcity:market ~ ~ ~
execute if data storage drcity:sites {ok:1b} run data modify storage drcity:sites market set from entity @s Pos
execute if data storage drcity:sites {ok:1b} run tellraw @s {"text":"已放置整座城市，已记录站位。","color":"green"}
execute unless data storage drcity:sites {ok:1b} run tellraw @s {"text":"请在主世界开阔平地试放，并确保周边 11 个区块已加载。","color":"red"}
