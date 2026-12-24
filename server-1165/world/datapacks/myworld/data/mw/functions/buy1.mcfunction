execute if score @s coins matches ..49 run tellraw @s {"text":"Не хватает монет","color":"red"}
execute if score @s coins matches 50.. run give @s minecraft:golden_apple 1
execute if score @s coins matches 50.. run scoreboard players remove @s coins 50
