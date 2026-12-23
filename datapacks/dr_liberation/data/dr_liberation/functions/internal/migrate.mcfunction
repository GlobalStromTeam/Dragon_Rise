# One-time import. Never restore a previous campaign over a new reset.
execute if score #goal dr_s75 matches 1.. run scoreboard players operation #goal dr_liberation = #goal dr_s75
execute if score #score dr_s75 matches 0.. run scoreboard players operation #score dr_liberation = #score dr_s75
execute if score #active dr_s75 matches 0..1 run scoreboard players operation #active dr_liberation = #active dr_s75
execute if score #won dr_s75 matches 0..1 run scoreboard players operation #won dr_liberation = #won dr_s75
bossbar remove dr_s75:area
scoreboard players set #migrated dr_liberation 1
scoreboard players reset #active dr_s75
scoreboard players reset #won dr_s75
scoreboard players reset #shown dr_s75
scoreboard players reset #max dr_s75
