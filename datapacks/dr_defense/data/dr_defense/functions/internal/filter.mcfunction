execute store result score #entry dr_owner run data get storage dr_defense:state pending[-1]
execute unless score #entry dr_owner = #key dr_owner run data modify storage dr_defense:state live append from storage dr_defense:state pending[-1]
data remove storage dr_defense:state pending[-1]
execute if data storage dr_defense:state pending[-1] run function dr_defense:internal/filter
