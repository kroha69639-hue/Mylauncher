execute unless entity @e[type=armor_stand,tag=mwspawn] run tellraw @s {"text":"Админ ещё не поставил спавн","color":"red"}
execute in minecraft:overworld run tp @s @e[type=armor_stand,tag=mwspawn,limit=1]
scoreboard players set @s spawn 0
