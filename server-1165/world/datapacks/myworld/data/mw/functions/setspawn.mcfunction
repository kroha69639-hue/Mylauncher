kill @e[type=armor_stand,tag=mwspawn]
forceload add ~ ~
summon armor_stand ~ ~ ~ {Tags:["mwspawn"],Invisible:1b,Marker:1b,Invulnerable:1b,NoGravity:1b}
setworldspawn ~ ~ ~
say Спавн установлен
