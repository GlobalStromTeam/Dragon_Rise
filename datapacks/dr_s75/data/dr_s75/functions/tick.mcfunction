execute unless score #score dr_s75 = #shown dr_s75 run function dr_s75:internal/update
execute unless score #goal dr_s75 = #max dr_s75 run function dr_s75:internal/update
execute as @e[type=minecraft:marker,tag=dr_s75_place] at @s run function dr_s75:internal/place
