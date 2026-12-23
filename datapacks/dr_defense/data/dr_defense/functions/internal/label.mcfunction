data merge entity @s {Marker:1b,DisabledSlots:4144959,Invisible:1b,Small:1b,Invulnerable:1b,NoGravity:1b,Silent:1b,CustomName:'{"text":"防守点","color":"aqua","bold":true}',CustomNameVisible:1b,Glowing:0b}
tag @s add dr_def_label
# 隐身 Marker 不绘制木架，头部透明玻璃提供原版轮廓。保留已占用的头槽。
execute unless data entity @s ArmorItems[3].id run item replace entity @s armor.head with minecraft:glass
effect give @s minecraft:glowing infinite 0 true
tag @s add dr_def_glow
