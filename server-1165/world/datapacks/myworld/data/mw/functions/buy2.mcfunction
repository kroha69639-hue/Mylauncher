execute if score @s coins matches ..79 run tellraw @s {"text":"Не хватает монет","color":"red"}
execute if score @s coins matches 80.. run give @s minecraft:ender_pearl 4
execute if score @s coins matches 80.. run scoreboard players remove @s coins 80
