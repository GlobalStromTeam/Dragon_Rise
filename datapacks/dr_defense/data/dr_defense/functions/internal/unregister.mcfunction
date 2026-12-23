scoreboard players operation #key dr_owner = @s dr_owner
data modify storage dr_defense:state pending set from storage dr_defense:state live
data modify storage dr_defense:state live set value []
execute if data storage dr_defense:state pending[-1] run function dr_defense:internal/filter
