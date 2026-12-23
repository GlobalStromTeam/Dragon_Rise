tag @e[type=dragonrise_reforge:s75_dvina,distance=..2] add dr_s75_before
function dragonrise_reforge:spawn/s75_dvina
execute as @e[type=dragonrise_reforge:s75_dvina,distance=..2,tag=!dr_s75_before,limit=1,sort=nearest] run function dr_s75:internal/register
tag @e[type=dragonrise_reforge:s75_dvina,distance=..2,tag=dr_s75_before] remove dr_s75_before
