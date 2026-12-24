execute if score @s shop matches 1 run tellraw @s ["", {"text": "Магазин. Убийство игрока = 100 монет", "color": "gold"}]
execute if score @s shop matches 1 run tellraw @s ["", {"text": "[Золотое яблоко - 50] ", "color": "yellow", "clickEvent": {"action": "run_command", "value": "/trigger shop set 2"}}]
execute if score @s shop matches 1 run tellraw @s ["", {"text": "[Эндер-жемчуг x4 - 80] ", "color": "yellow", "clickEvent": {"action": "run_command", "value": "/trigger shop set 3"}}]
execute if score @s shop matches 1 run tellraw @s ["", {"text": "[Алмазный меч - 200] ", "color": "yellow", "clickEvent": {"action": "run_command", "value": "/trigger shop set 4"}}]
execute if score @s shop matches 1 run tellraw @s ["", {"text": "[Тотем бессмертия - 500] ", "color": "yellow", "clickEvent": {"action": "run_command", "value": "/trigger shop set 5"}}]
execute if score @s shop matches 2 run function mw:buy1
execute if score @s shop matches 3 run function mw:buy2
execute if score @s shop matches 4 run function mw:buy3
execute if score @s shop matches 5 run function mw:buy4
scoreboard players set @s shop 0
