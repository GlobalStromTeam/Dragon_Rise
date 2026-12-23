# Old admin score commands are accepted on upgraded worlds. New values take precedence.
execute if score #goal dr_liberation = #max dr_liberation if score #goal dr_s75 matches -2147483648.. unless score #goal dr_s75 = #max dr_liberation run scoreboard players operation #goal dr_liberation = #goal dr_s75
execute if score #score dr_liberation = #shown dr_liberation if score #score dr_s75 matches -2147483648.. unless score #score dr_s75 = #shown dr_liberation run scoreboard players operation #score dr_liberation = #score dr_s75
execute unless score #score dr_liberation = #shown dr_liberation run function dr_liberation:internal/update
execute unless score #goal dr_liberation = #max dr_liberation run function dr_liberation:internal/update
