class_name School
extends World
## Этажи интерната по текстовым планам. Клетка плана = 2 м.
const H := 3.2
var plan: Array
var spots := {}       # буква/цифра -> Vector3
var lockers: Array = []
var lamps: Array = []
var doors := {}       # 'A'.. -> MeshInstance3D

const PLANS := {
"floor1": [
"########################",
"#s..1#.dd..#l.ll.#..2.##",
"#....#.....#.....#....##",
"#s..%#..d..#.....#b...##",
"##.####.#####.######.###",
"#.....................W#",
"#l.l..........l.l......#",
"####.#####E..E####.#####",
"#....#...#....#..#....3#",
"#.pp.....#....#..#.%...#",
"#.......%#.S..#F.......#",
"#...4....#....#..#..s..#",
"########################"],
"floor2": [
"########################",
"#.dd.dd.#.b.b.b.#...K.##",
"#.......#.......#..d..##",
"#1dd.dd.#.b.b.b2#s...s##",
"#.......#.......###C####",
"####.#######.##.....####",
"#.S......%.........%..##",
"#...l......l.....l....##",
"###.######.#######.#####",
"#....#.......#........##",
"#.dd.#.s.s.s.#.dd.dd..##",
"#.3..#.....4.#......5.##",
"#....#.s.s.s.#.dd.dd..##",
"########################"],
"cellar": [
"##########################",
"#S...#.....#......#....1.#",
"#....#.###.#.####.#.####.#",
"#.##.....#...#2.....#....#",
"#.##.###.#####.###.##.##.#",
"#.l....#.....l...#....#l.#",
"####.#.#####.###.####.#.##",
"#3...#.....#...#....#....#",
"#.####.###.###.####.####.#",
"#....l...#...l.....l...V.#",
"#.##.###.###.#####.##.####",
"#..#.#4.....#...#..#.....#",
"##.#.#.####.#.#.#.##.###G#",
"#..l...#......#....l.#..K#",
"##########################"],
}

func pos(c: float, r: float) -> Vector3:
	return Vector3((c - plan[0].length() / 2.0) * 2.0, 0, (r - plan.size() / 2.0) * 2.0)

func build(kind: String) -> void:
	plan = PLANS[kind]
	var w: int = plan[0].length()
	var h := plan.size()
	setup_grid(-w, -h, w * 2 + 1, h * 2 + 1)
	var cellar := kind == "cellar"
	var wm := mat("brick", 0.6, Color(0.7, 0.65, 0.65)) if cellar else mat("wall_green" if kind == "floor1" else "wall_blue", 0.3125)
	var fm := mat("concrete", 0.35, Color(0.6, 0.6, 0.6)) if cellar else mat("floor" if kind == "floor1" else "wood", 0.4)
	box(Vector3(-1, -0.25, -1), Vector3(w * 2, 0.5, h * 2), fm, false)
	var fb := Node3D.new()
	fb.position = Vector3(-1, -0.5, -1)
	add_child(fb)
	var sb := StaticBody3D.new()
	var cs := CollisionShape3D.new()
	var bs := BoxShape3D.new()
	bs.size = Vector3(w * 2, 1, h * 2)
	cs.shape = bs
	sb.add_child(cs)
	fb.add_child(sb)
	box(Vector3(-1, H + 0.15, -1), Vector3(w * 2, 0.3, h * 2), mat("concrete", 0.3, Color(0.55, 0.55, 0.52)))
	seed(607 + kind.hash())
	for r in h:
		var c := 0
		while c < w:
			if plan[r][c] == "#":
				var e := c
				while e + 1 < w and plan[r][e + 1] == "#":
					e += 1
				box(pos((c + e) / 2.0, r) + Vector3(0, H / 2, 0), Vector3((e - c + 1) * 2, H, 2), wm, true)
				c = e + 1
				continue
			_cell(plan[r][c], pos(c, r), c, r, cellar)
			c += 1
	randomize()

func _cell(ch: String, p: Vector3, c: int, r: int, cellar: bool) -> void:
	if not spots.has(ch):
		spots[ch] = p
	if randf() < 0.28:   # мусор на полу
		for i in 1 + randi() % 4:
			var paper := randf() < 0.6
			var m := box(p + Vector3(randf_range(-0.9, 0.9), 0.012 + randf() * 0.01, randf_range(-0.9, 0.9)),
				Vector3(0.21, 0.004, 0.3) if paper else Vector3(randf_range(0.08, 0.3), randf_range(0.04, 0.12), randf_range(0.08, 0.25)),
				flat(Color(0.65, 0.62, 0.5)) if paper else mat("concrete", 1.0))
			m.rotation.y = randf() * TAU
	if ch == "." and (c + r * 3) % 11 == 0:
		box(p + Vector3(0, H - 0.25, 0), Vector3(0.03, 0.5, 0.03), flat(Color.BLACK))
		var bulb := box(p + Vector3(0, H - 0.55, 0), Vector3(0.12, 0.16, 0.12), flat(Color(0.25, 0.22, 0.18)))
		var l := omni(p + Vector3(0, H - 0.7, 0), Color(1.0, 0.75, 0.45), 0.0, 7.0)
		lamps.append([l, bulb])
	if cellar and ch != "#" and (c + r) % 4 == 0:   # трубы под потолком
		for o in [-0.6, -0.35]:
			var cm := CylinderMesh.new()
			cm.top_radius = 0.09
			cm.bottom_radius = 0.09
			cm.height = 2.0
			mesh(cm, p + Vector3(0, H - 0.25, o), mat("metal", 1.0, Color(0.9, 0.6, 0.45)), null, Vector3(0, 0, PI / 2))
	match ch:
		"d": desk(p)
		"l": locker(p, r)
		"b": bed(p)
		"s": shelf(p)
		"p": piano(p)
		"%": debris(p)
		"E":   # колонны
			box(p + Vector3(0, H / 2, 0), Vector3(0.6, H, 0.6), mat("concrete", 0.6), true)
		"C", "G":   # запертые двери
			var d := box(p + Vector3(0, H / 2, 0), Vector3(2.0, H, 0.25), mat("metal", 0.6, Color(0.75, 0.5, 0.4)), true)
			doors[ch] = d
		"W":
			box(p + Vector3(0.94, 1.6, 0), Vector3(0.08, 1.3, 1.4), flat(Color(0.12, 0.18, 0.32), 0.3, 0.6))
			for i in 3:
				box(p + Vector3(0.88, 1.2 + i * 0.4, 0), Vector3(0.05, 0.14, 1.7), mat("wood", 1.2))
			omni(p + Vector3(0.3, 2.0, 0), Color(0.4, 0.5, 0.9), 1.0, 7)

func desk(p: Vector3) -> void:
	var root := Node3D.new()
	root.position = p
	root.rotation.y = randf_range(-0.3, 0.3)
	add_child(root)
	var m := mat("wood", 1.2, Color(0.75, 0.9, 0.8))
	box(Vector3(0, 0.72, 0), Vector3(1.2, 0.06, 0.65), m, false, root)
	box(Vector3(0, 0.45, 0.55), Vector3(0.5, 0.05, 0.45), m, false, root)
	box(Vector3(0, 0.72, 0.77), Vector3(0.5, 0.5, 0.04), m, false, root)
	for x in [-0.55, 0.55]:
		box(Vector3(x, 0.36, 0), Vector3(0.05, 0.72, 0.55), mat("metal"), false, root)
	for x in [-0.2, 0.2]:
		for z in [0.37, 0.73]:
			box(Vector3(x, 0.22, z), Vector3(0.04, 0.44, 0.04), mat("metal"), false, root)
	collide(root, Vector3(1.2, 0.8, 0.9), Vector3(0, 0.4, 0.2))

func locker(p: Vector3, _r: int) -> void:
	var m := mat("metal", 0.8, Color(0.55, 0.75, 0.7))
	var root := Node3D.new()
	root.position = p
	add_child(root)
	# открывается в сторону свободной клетки
	var face := Vector3.BACK
	for d in [Vector3.BACK, Vector3.FORWARD, Vector3.RIGHT, Vector3.LEFT]:
		var c := roundi((p.x + d.x * 2) / 2.0 + plan[0].length() / 2.0)
		var rr := roundi((p.z + d.z * 2) / 2.0 + plan.size() / 2.0)
		if rr >= 0 and rr < plan.size() and c >= 0 and c < plan[0].length() and plan[rr][c] == ".":
			face = d
			break
	root.rotation.y = atan2(face.x, face.z)
	box(Vector3(0, 1.0, -0.3), Vector3(1.0, 2.0, 0.08), m, false, root)
	for x in [-0.5, 0.5]:
		box(Vector3(x, 1.0, 0), Vector3(0.06, 2.0, 0.65), m, false, root)
	box(Vector3(0, 2.0, 0), Vector3(1.06, 0.06, 0.66), m, false, root)
	for i in 7:   # дверца с прорезями
		box(Vector3(0, 0.09 + i * 0.16 if i < 6 else 1.64, 0.33), Vector3(0.94, 0.15 if i < 6 else 0.6, 0.03), m, false, root)
	for i in 4:
		box(Vector3(0, 1.0 + i * 0.09, 0.33), Vector3(0.94, 0.045, 0.03), m, false, root)
	box(Vector3(0.3, 0.95, 0.36), Vector3(0.04, 0.14, 0.03), flat(Color(0.7, 0.7, 0.7), 0.2, 0, 1), false, root)
	collide(root, Vector3(1.06, 2.0, 0.7), Vector3(0, 1, 0))
	lockers.append({"pos": p, "face": face})

func bed(p: Vector3) -> void:
	var m := mat("metal", 1.2, Color(0.8, 0.85, 0.9))
	for z in [-0.9, 0.9]:
		for x in [-0.4, 0.4]:
			box(p + Vector3(x, 0.45, z), Vector3(0.05, 0.9, 0.05), m)
		for y in [0.65, 0.88]:
			box(p + Vector3(0, y, z), Vector3(0.8, 0.04, 0.04), m)
	box(p + Vector3(0, 0.38, 0), Vector3(0.82, 0.08, 1.8), m)
	box(p + Vector3(0, 0.48, 0), Vector3(0.76, 0.14, 1.72), mat("fabric", 1.0, Color(0.55, 0.52, 0.42)))
	box(p + Vector3(0.02, 0.59, -0.6), Vector3(0.6, 0.12, 0.38), mat("fabric", 2.0, Color(0.7, 0.68, 0.6)))
	var n := Node3D.new()
	n.position = p
	add_child(n)
	collide(n, Vector3(0.85, 0.8, 1.85), Vector3(0, 0.4, 0))

func shelf(p: Vector3) -> void:
	var w := mat("wood", 1.0, Color(0.6, 0.5, 0.45))
	var n := Node3D.new()
	n.position = p
	add_child(n)
	for x in [-0.8, 0.8]:
		box(Vector3(x, 1.0, 0), Vector3(0.06, 2.0, 0.5), w, false, n)
	for k in 5:
		box(Vector3(0, 0.08 + k * 0.48, 0), Vector3(1.6, 0.05, 0.5), w, false, n)
		var x := -0.72
		while k < 4 and x < 0.7:
			var bw := randf_range(0.04, 0.09)
			if randf() < 0.75:
				var bh := randf_range(0.22, 0.38)
				box(Vector3(x, 0.11 + k * 0.48 + bh / 2, 0), Vector3(bw, bh, 0.28), flat(Color.from_hsv(randf(), 0.5, randf_range(0.2, 0.5))), false, n)
			x += bw + 0.01
	collide(n, Vector3(1.66, 2.0, 0.52), Vector3(0, 1, 0))

func piano(p: Vector3) -> void:
	var blk := flat(Color(0.03, 0.02, 0.02), 0.15)
	box(p + Vector3(0, 0.65, 0), Vector3(1.6, 1.3, 0.55), blk, true)
	box(p + Vector3(0, 0.72, 0.38), Vector3(1.5, 0.1, 0.28), blk)
	for i in 28:
		box(p + Vector3(-0.68 + i * 0.05, 0.78, 0.4), Vector3(0.045, 0.02, 0.2), flat(Color(0.8, 0.76, 0.62)))
		if not i % 7 in [2, 6]:
			box(p + Vector3(-0.655 + i * 0.05, 0.8, 0.35), Vector3(0.025, 0.02, 0.11), blk)

func debris(p: Vector3) -> void:
	for i in 9:
		var m := box(p + Vector3(randf_range(-0.7, 0.7), randf_range(0.05, 0.3), randf_range(-0.7, 0.7)),
			Vector3(randf_range(0.2, 0.9), randf_range(0.06, 0.18), randf_range(0.1, 0.4)),
			mat("wood", 1.0) if i % 3 == 0 else mat("concrete", 0.8))
		m.rotation = Vector3(randf_range(-0.5, 0.5), randf() * TAU, randf_range(-0.5, 0.5))
	var n := Node3D.new()
	n.position = p
	add_child(n)
	collide(n, Vector3(1.3, 0.6, 1.3), Vector3(0, 0.3, 0))

func power(on: bool) -> void:
	for a in lamps:
		a[0].light_energy = 0.9 if on else 0.0
		a[1].material_override = flat(Color(1.0, 0.8, 0.5), 1, 2.5) if on else flat(Color(0.25, 0.22, 0.18))

func open_door(ch: String) -> void:
	if doors.has(ch):
		remove_solid(doors[ch])
		doors.erase(ch)
