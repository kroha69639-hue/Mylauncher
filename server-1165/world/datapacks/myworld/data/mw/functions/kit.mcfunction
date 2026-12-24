execute if score @s kitcd matches 1.. run tellraw @s {"text":"Кит можно брать раз в 5 минут","color":"red"}
execute if score @s kitcd matches ..0 run function mw:givekit
scoreboard players set @s kit 0
