scoreboard objectives add dr_def dummy
scoreboard objectives add dr_seen dummy
team add dr_idle
team modify dr_idle collisionRule never
bossbar add dr_defense:p1 {"text":"区域防守 1"}
bossbar set dr_defense:p1 color green
bossbar add dr_defense:p2 {"text":"区域防守 2"}
bossbar set dr_defense:p2 color green
bossbar add dr_defense:p3 {"text":"区域防守 3"}
bossbar set dr_defense:p3 color green
bossbar add dr_defense:p4 {"text":"区域防守 4"}
bossbar set dr_defense:p4 color green
bossbar add dr_defense:p5 {"text":"区域防守 5"}
bossbar set dr_defense:p5 color green
bossbar add dr_defense:p6 {"text":"区域防守 6"}
bossbar set dr_defense:p6 color green
bossbar add dr_defense:p7 {"text":"区域防守 7"}
bossbar set dr_defense:p7 color green
bossbar add dr_defense:p8 {"text":"区域防守 8"}
bossbar set dr_defense:p8 color green
data modify storage dr_defense:state installed set value 1b
