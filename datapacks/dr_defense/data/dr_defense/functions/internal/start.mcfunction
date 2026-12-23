execute store success score #created dr_def run summon minecraft:armor_stand ~ ~ ~ {Tags:["dr_defense_trigger","dr_defense_site"],Invulnerable:1b,NoGravity:1b,Silent:1b,Marker:1b,Glowing:1b}
execute if score #created dr_def matches 1 run function dr_defense:internal/delete
