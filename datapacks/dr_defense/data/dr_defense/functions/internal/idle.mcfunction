data merge entity @s {Tags:["dr_defense_idle","dr_defense_site"],Size:0,NoAI:1b,NoGravity:1b,Silent:1b,Invulnerable:1b,PersistenceRequired:1b,Glowing:1b,Motion:[0.0d,0.0d,0.0d],DeathLootTable:"minecraft:empty",Attributes:[{Name:"minecraft:generic.attack_damage",Base:0.0d},{Name:"minecraft:generic.movement_speed",Base:0.0d}]}
team join dr_idle @s
effect give @s minecraft:invisibility infinite 0 true
execute if score #armored dr_def matches 1 run tag @s add dr_def_armor
execute if score #infantry dr_def matches 1 run tag @s add dr_def_infantry
execute if score #mode dr_max matches 3 run tag @s add dr_def_3
execute if score #mode dr_max matches 6 run tag @s add dr_def_6
