execute if score @s coins matches ..199 run tellraw @s {"text":"Не хватает монет","color":"red"}
execute if score @s coins matches 200.. run give @s minecraft:diamond_sword 1
execute if score @s coins matches 200.. run scoreboard players remove @s coins 200
