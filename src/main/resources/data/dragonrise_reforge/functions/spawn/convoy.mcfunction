# Two scout cars escort a tank. Leave 26 blocks of open ground along Z.
execute positioned ~ ~ ~10 run function dragonrise_reforge:spawn/ba10_patrol
function dragonrise_reforge:spawn/t55a_patrol
execute positioned ~ ~ ~-10 run function dragonrise_reforge:spawn/ba10_patrol
