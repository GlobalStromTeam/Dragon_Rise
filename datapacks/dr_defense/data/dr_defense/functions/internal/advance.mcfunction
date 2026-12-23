scoreboard players operation @s dr_seen = #clock dr_def
scoreboard players add @s dr_def 1
execute if score @s dr_def >= #goal dr_def run function dr_defense:internal/finish
execute unless entity @s[tag=dr_defense_done] run function dr_defense:internal/show
