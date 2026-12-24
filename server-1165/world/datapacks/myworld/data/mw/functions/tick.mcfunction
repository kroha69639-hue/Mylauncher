execute as @a[tag=!joined] run function mw:join
scoreboard players enable @a menu
execute as @a[scores={menu=1..}] at @s run function mw:menu
scoreboard players enable @a spawn
execute as @a[scores={spawn=1..}] at @s run function mw:spawn
scoreboard players enable @a rtp
execute as @a[scores={rtp=1..}] at @s run function mw:rtp
scoreboard players enable @a kit
execute as @a[scores={kit=1..}] at @s run function mw:kit
scoreboard players enable @a shop
execute as @a[scores={shop=1..}] at @s run function mw:shop
scoreboard players remove @a[scores={kitcd=1..}] kitcd 1
execute as @a[scores={kills=1..}] run function mw:reward
