execute if score @s dr_def matches 1.. run function dr_defense:internal/cleanup
execute if score @s dr_def matches 10.. run function dr_defense:internal/finish
execute if score @s dr_def matches 1..9 run function dr_defense:internal/prepare
execute if score @s dr_def matches 0 run function dr_defense:internal/begin
