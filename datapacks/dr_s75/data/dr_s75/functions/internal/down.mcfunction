execute if score #left dr_s75 matches 1 run function dr_s75:internal/clear
execute if score #left dr_s75 matches 1.. if score #active dr_liberation matches 1 run function dr_liberation:internal/point
execute if score #left dr_s75 matches 1.. run scoreboard players remove #left dr_s75 1
execute if score #left dr_s75 matches 1.. run function dr_s75:status
