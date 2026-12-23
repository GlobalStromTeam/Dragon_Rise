execute store result score #entry dr_owner run data get storage dr_defense:state pending[-1]
execute if score #entry dr_owner = #unit dr_owner run scoreboard players set #found dr_def 1
data remove storage dr_defense:state pending[-1]
execute if score #found dr_def matches 0 if data storage dr_defense:state pending[-1] run function dr_defense:internal/lookup
