execute unless data storage drcity:sites oasis unless data storage drcity:sites elms unless data storage drcity:sites market run tellraw @s {"text": "没有手动放置记录。用 /function drcity:find 查找自然生成的小城。", "color": "gold"}
execute if data storage drcity:sites oasis run tellraw @s [{"text": "枣井城 · 主世界  ", "color": "gold"}, {"nbt": "oasis", "storage": "drcity:sites"}]
execute if data storage drcity:sites elms run tellraw @s [{"text": "榆钟城 · 主世界  ", "color": "gold"}, {"nbt": "elms", "storage": "drcity:sites"}]
execute if data storage drcity:sites market run tellraw @s [{"text": "红土城 · 主世界  ", "color": "gold"}, {"nbt": "market", "storage": "drcity:sites"}]
