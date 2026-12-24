execute if score @s coins matches ..499 run tellraw @s {"text":"Не хватает монет","color":"red"}
execute if score @s coins matches 500.. run give @s minecraft:totem_of_undying 1
execute if score @s coins matches 500.. run scoreboard players remove @s coins 500
