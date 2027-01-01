class_name Town
extends World
## Владивосток, 1 января 1997 года. Двор, улица Тихая, бухта, заброшенное общежитие.
var window_board: Node3D
static var _twosided := {}
var crate: Node3D
var ghost_window: Vector3 = Vector3(3.5, 4.6, -165.9)

func build(morning := false) -> void:
	setup_grid(-56, -184, 113, 240)
	var snow := mat("snow", 0.2)
	var g := PlaneMesh.new()
	g.size = Vector2(30, 30)
	g.subdivide_width = 4
	g.subdivide_depth = 4
	for i in range(-3, 3):   # снег плитками, чтобы фонари освещали каждую
		for j in range(-7, 3):
			mesh(g, Vector3(i * 30 + 15, 0, j * 30 + 15), snow)
	var floor_body := Node3D.new()
	floor_body.position = Vector3(0, -0.5, -75)
	add_child(floor_body)
	var b := StaticBody3D.new()
	var cs := CollisionShape3D.new()
	var bs := BoxShape3D.new()
	bs.size = Vector3(220, 1, 300)
	cs.shape = bs
	b.add_child(cs)
	floor_body.add_child(b)
	# дорога
	street()
	for i in range(0, 130, 6):
		box(Vector3(0, 0.015, -8 - i), Vector3(0.15, 0.01, 2.4), flat(Color(0.75, 0.75, 0.7)))
	# ── двор
	house(Vector3(-19, 0, 10), 24, 5, "panel", PI / 2, true)
	house(Vector3(19, 0, 10), 24, 5, "panel2", -PI / 2, true)
	house(Vector3(0, 0, 38), 30, 9, "panel3", PI, true)
	house(Vector3(-20, 0, -30), 30, 5, "panel3", PI / 2)
	house(Vector3(20, 0, -20), 20, 9, "panel", -PI / 2)
	house(Vector3(-20, 0, -80), 24, 9, "panel2", PI / 2)
	house(Vector3(-20, 0, -112), 24, 5, "panel", PI / 2)
	house(Vector3(22, 0, -118), 26, 5, "panel3", -PI / 2)
	garage(Vector3(-11, 0, -3))
	swing(Vector3(8, 0, 6))
	sandbox(Vector3(8, 0, 13))
	bench(Vector3(-9, 0, 14), PI / 2)
	bench(Vector3(-9, 0, 18), PI / 2)
	fir(Vector3(0, 0, 14), true)
	city()
	car("zhiguli", Vector3(-9, 0, 6), 0.15, Color(0.5, 0.08, 0.07))
	car("japan", Vector3(9.5, 0, -1), PI - 0.1, Color(0.85, 0.86, 0.88))
	car("volga", Vector3(-10, 0, 23), PI / 2, Color(0.06, 0.07, 0.09))
	# ── улица
	car("buhanka", Vector3(5.8, 0, -22), 0.0, Color(0.23, 0.3, 0.2))
	car("japan", Vector3(-2, 0, -36), PI, Color(0.12, 0.2, 0.42))
	car("zhiguli", Vector3(5.6, 0, -62), 0.0, Color(0.8, 0.72, 0.45))
	car("japan", Vector3(-5.8, 0, -92), 0.05, Color(0.4, 0.05, 0.1))
	car("volga", Vector3(2, 0, -103), 0.0, Color(0.7, 0.72, 0.7))
	kiosk(Vector3(8, 0, -46))
	bus_stop(Vector3(-7, 0, -58))
	for i in 9:
		lamp(Vector3(5.0 if i % 2 == 0 else -5.0, 0, -6 - i * 14))
	for p in [Vector3(-9,0,-44), Vector3(-11,0,-70), Vector3(12,0,-36), Vector3(-9,0,-98), Vector3(11,0,-104), Vector3(-13,0,-135), Vector3(14,0,-138), Vector3(-6,0,-140)]:
		fir(p, false)
	bay(Vector3(0, 0, -82))
	# ── забор и интернат
	for i in range(-65, 37):
		if i == 9 or i == 10:
			continue     # дыра в заборе
		var tin := mat("metal", 0.5, Color(0.62, 0.72, 0.8) if posmod(i, 7) else Color(0.7, 0.5, 0.4))
		box(Vector3(i * 0.8, 1.0, -146), Vector3(0.79, 2.0 + 0.06 * posmod(i, 3), 0.05), tin, true)
		for k in 3:
			box(Vector3(i * 0.8 - 0.26 + k * 0.26, 1.0, -145.955), Vector3(0.07, 2.0, 0.035), tin)
	box(Vector3(-11.2, 1.5, -145.93), Vector3(82, 0.12, 0.06), mat("wood", 0.7))
	label("СТОЙ! ОПАСНАЯ ЗОНА", Vector3(-2, 1.4, -145.9), 60, Color(0.8, 0.1, 0.1))
	school()
	chimneys()
	signs()
	# границы
	wall(Vector3(-52, 2, -65), Vector3(1, 4, 240))
	wall(Vector3(29, 2, -65), Vector3(1, 4, 240))
	wall(Vector3(-11, 2, 43), Vector3(84, 4, 1))
	for i in 11:   # сопки с огоньками
		var s := SphereMesh.new()
		s.radius = 60
		s.height = 120
		var x := -250.0 + i * 50
		var m := mesh(s, Vector3(x, -30 - (i % 3) * 7, -330 - (i % 2) * 30), flat(Color(0.09, 0.11, 0.16) if not morning else Color(0.35, 0.33, 0.42), 1.0))
		m.scale = Vector3(1, 0.8, 0.5)
		for k in 10:
			box(Vector3(x + randf_range(-30, 30), randf_range(1, 16), -294 - (i % 2) * 30), Vector3(0.5, 0.5, 0.1), flat(Color(1, 0.75, 0.4), 1, 2.0))

func house(pos: Vector3, w: float, floors: int, tex: String, yaw: float, doors := false) -> void:
	var root := Node3D.new()
	root.position = pos
	root.rotation.y = yaw
	add_child(root)
	var h := floors * 2.8 + 0.8
	var d := 9.0
	box(Vector3(0, h / 2, 0), Vector3(w, h, d), mat(tex, 0.36), true, root)
	box(Vector3(0, h + 0.1, 0), Vector3(w + 0.4, 0.25, d + 0.4), mat("snow", 0.3), false, root)
	box(Vector3(0, 0.4, 0), Vector3(w + 0.1, 0.8, d + 0.1), mat("concrete", 0.5), false, root)
	var frame := flat(Color(0.82, 0.8, 0.74))
	var dark := flat(Color(0.05, 0.07, 0.11), 0.1, 0.0, 0.5)
	var lit := [flat(Color(1.0, 0.72, 0.35), 1, 1.3), flat(Color(0.95, 0.85, 0.55), 1, 1.1), flat(Color(0.45, 0.62, 1.0), 1, 0.9)]
	var n := int((w - 2) / 2.6)
	for f in floors:
		for i in n:
			var x := -w / 2 + 2.0 + i * (w - 4) / maxf(1, n - 1)
			var y := 2.3 + f * 2.8
			var glass: Material = lit[randi() % 3] if randf() < 0.2 else dark
			box(Vector3(x, y, d / 2 + 0.03), Vector3(1.4, 1.35, 0.06), frame, false, root)
			box(Vector3(x, y, d / 2 + 0.07), Vector3(1.22, 1.17, 0.04), glass, false, root)
			box(Vector3(x, y, d / 2 + 0.1), Vector3(0.07, 1.17, 0.03), frame, false, root)
			box(Vector3(x + 0.31, y + 0.25, d / 2 + 0.1), Vector3(0.6, 0.06, 0.03), frame, false, root)
			box(Vector3(x, y - 0.72, d / 2 + 0.14), Vector3(1.5, 0.07, 0.25), flat(Color(0.75, 0.78, 0.85)), false, root)
			if i % 3 == 1 and f > 0:   # балкон
				box(Vector3(x, y - 0.95, d / 2 + 0.55), Vector3(2.0, 0.12, 1.05), mat("concrete", 0.6), false, root)
				box(Vector3(x, y - 0.45, d / 2 + 1.05), Vector3(2.0, 0.9, 0.08), mat("metal", 0.8, Color(0.6, 0.75, 0.8)), false, root)
			if randf() < 0.07:   # гирлянда
				for k in 9:
					box(Vector3(x - 0.6 + k * 0.15, y + 0.5 - 0.06 * sin(k), d / 2 + 0.13), Vector3(0.05, 0.05, 0.03), flat([Color.RED, Color.GREEN, Color.YELLOW, Color.CYAN][k % 4], 1, 3.0), false, root)
	for x in [-w / 2 + 0.3, w / 2 - 0.3]:   # водостоки
		box(Vector3(x, h / 2, d / 2 + 0.12), Vector3(0.14, h, 0.14), mat("metal", 1.0, Color(0.6, 0.62, 0.65)), false, root)
	for i in int(w / 5):   # антенны на крыше
		var x := -w / 2 + 2.5 + i * 5.0
		box(Vector3(x, h + 1.0, 0), Vector3(0.05, 1.7, 0.05), flat(Color(0.08, 0.08, 0.09)), false, root)
		for k in 3:
			box(Vector3(x, h + 1.25 + k * 0.25, 0), Vector3(0.8 - k * 0.18, 0.03, 0.03), flat(Color(0.08, 0.08, 0.09)), false, root)
	if doors:
		for x in [-w / 4, w / 4]:
			for k in 9:   # сосульки
				var ic := CylinderMesh.new()
				ic.top_radius = 0.025
				ic.bottom_radius = 0.0
				ic.height = 0.12 + (k * 7 % 5) * 0.06
				ic.radial_segments = 5
				ic.rings = 1
				mesh(ic, Vector3(x - 1.0 + k * 0.25, 2.38 - ic.height / 2, d / 2 + 1.22), flat(Color(0.75, 0.85, 1.0), 0.1, 0.2, 0.3), root)
			label("Подъезд %d" % (1 if x < 0 else 2), Vector3(x, 2.75, d / 2 + 0.06), 34, Color(0.1, 0.1, 0.12), root)
			box(Vector3(x, 1.1, d / 2 + 0.08), Vector3(1.4, 2.2, 0.12), mat("metal", 0.7, Color(0.55, 0.42, 0.35)), false, root)
			box(Vector3(x, 2.45, d / 2 + 0.6), Vector3(2.2, 0.14, 1.3), mat("concrete", 0.6), false, root)
			omni(Vector3(x, 2.2, d / 2 + 0.7), Color(1, 0.75, 0.4), 1.2, 6, root)

func car(kind: String, pos: Vector3, yaw: float, color: Color) -> void:
	var root := Node3D.new()
	root.position = pos
	root.rotation.y = yaw
	add_child(root)
	var paint := flat(color, 0.25, 0.0, 0.55)
	var glass := flat(Color(0.08, 0.11, 0.15), 0.05, 0.0, 0.8)
	var chrome := flat(Color(0.7, 0.72, 0.75), 0.2, 0.0, 0.9)
	var W := 1.68
	var L := 4.2
	var body: Array
	var cab: Array
	var roof: Array
	match kind:
		"zhiguli":
			body = [[-2.05,0.38],[-2.08,0.9],[-1.35,0.94],[0.95,0.93],[2.05,0.84],[2.08,0.38]]
			cab = [[-1.25,0.93],[-0.85,1.43],[0.45,1.43],[1.0,0.93]]
		"volga":
			W = 1.8
			L = 4.8
			body = [[-2.38,0.4],[-2.42,0.82],[-2.0,0.98],[-1.35,0.97],[1.0,0.98],[1.9,0.95],[2.35,0.8],[2.4,0.4]]
			cab = [[-1.45,0.97],[-0.95,1.49],[0.4,1.5],[1.05,0.98]]
		"japan":
			body = [[-2.15,0.36],[-2.18,0.88],[-1.6,1.0],[0.9,0.96],[1.95,0.75],[2.18,0.62],[2.16,0.36]]
			cab = [[-1.6,0.98],[-0.85,1.4],[0.2,1.41],[1.15,0.95]]
		"buhanka":
			W = 1.94
			L = 4.4
			body = [[-2.15,0.5],[-2.18,1.25],[2.1,1.25],[2.2,0.95],[2.2,0.5]]
			cab = [[-2.15,1.25],[-2.05,2.05],[1.7,2.05],[2.1,1.25]]
	_extrude(root, body, W, paint, 0.0)
	_extrude(root, cab, W - 0.22, glass, 0.0)
	# крыша, стойки, снег
	var r0: Array = cab[1]
	var r1: Array = cab[2]
	var rz: float = (r0[0] + r1[0]) / 2
	var rl: float = r1[0] - r0[0]
	box(Vector3(0, r0[1] + 0.03, rz), Vector3(W - 0.18, 0.08, rl + 0.1), paint, false, root)
	box(Vector3(0, r0[1] + 0.11, rz), Vector3(W - 0.35, 0.1, rl - 0.15), mat("snow", 0.8), false, root)
	for s in [-1, 1]:
		var x: float = s * (W - 0.21) / 2
		for z in [rz - 0.1, r0[0] + 0.05, r1[0] - 0.05]:
			box(Vector3(x, (body[2][1] + r0[1]) / 2, z), Vector3(0.05, r0[1] - body[2][1], 0.09), paint, false, root)
		box(Vector3(s * (W / 2 + 0.005), 0.74, 0), Vector3(0.02, 0.05, L * 0.8), chrome, false, root)
		box(Vector3(s * (W / 2 + 0.1), 1.05 if kind != "buhanka" else 1.45, r1[0] + 0.15), Vector3(0.16, 0.11, 0.08), paint, false, root)
		for z in [-L * 0.31, L * 0.31]:
			var tire := CylinderMesh.new()
			tire.top_radius = 0.34
			tire.bottom_radius = 0.34
			tire.height = 0.24
			var p := Vector3(s * (W / 2 - 0.07), 0.34, z)
			mesh(tire, p, flat(Color(0.03, 0.03, 0.03), 0.95), root, Vector3(0, 0, PI / 2))
			var hub := CylinderMesh.new()
			hub.top_radius = 0.18
			hub.bottom_radius = 0.18
			hub.height = 0.26
			mesh(hub, p, chrome, root, Vector3(0, 0, PI / 2))
			box(Vector3(s * (W / 2), 0.72, z), Vector3(0.05, 0.08, 0.82), flat(color.darkened(0.5), 0.5), false, root)
		var fz: float = body[body.size() - 1][0]
		var bz: float = body[0][0]
		box(Vector3(s * W * 0.32, 0.68, fz + 0.01), Vector3(0.34, 0.16, 0.04), flat(Color(0.9, 0.9, 0.8), 0.1, 0.25), false, root)
		box(Vector3(s * W * 0.34, 0.74, bz - 0.03), Vector3(0.3, 0.14, 0.04), flat(Color(0.6, 0.03, 0.02), 0.2, 0.5), false, root)
	for e in [body[0][0] - 0.05, body[body.size() - 1][0] + 0.05]:
		box(Vector3(0, 0.46, e), Vector3(W + 0.04, 0.16, 0.12), chrome, false, root)
		box(Vector3(0, 0.6, e - signf(e) * 0.02), Vector3(0.5, 0.12, 0.03), flat(Color.WHITE), false, root)
		label("В %d ПК 25" % (100 + randi() % 800), Vector3(0, 0.6, e + signf(e) * 0.001), 18, Color.BLACK, root, 0.0 if e > 0 else PI)
	box(Vector3(0, 0.66, body[body.size() - 1][0] + 0.005), Vector3(0.6, 0.2, 0.03), mat("metal", 3.0), false, root)
	collide(root, Vector3(W, 1.5, L), Vector3(0, 0.75, 0))

## Боковой профиль [z, y], вытянутый по ширине со скошенными боками.
func _extrude(root: Node3D, prof: Array, w: float, material: Material, y0: float) -> void:
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	st.set_smooth_group(-1)
	var pts := PackedVector2Array()
	var cz := 0.0
	var cy := 0.0
	for p in prof:
		pts.append(Vector2(p[0], p[1] + y0))
		cz += p[0] / prof.size()
		cy += (p[1] + y0) / prof.size()
	var rings: Array = []
	for lv in [[-w / 2, 0.93], [-w / 2 + 0.09, 1.0], [w / 2 - 0.09, 1.0], [w / 2, 0.93]]:
		var ring: Array = []
		for p in pts:
			ring.append(Vector3(lv[0], cy + (p.y - cy) * lv[1], cz + (p.x - cz) * (0.5 + lv[1] * 0.5)))
		rings.append(ring)
	var quad := func(a, b, c, d):
		for v in [a, b, c, a, c, d]:
			st.add_vertex(v)
	for r in 3:
		for i in pts.size():
			var j := (i + 1) % pts.size()
			quad.call(rings[r][i], rings[r][j], rings[r + 1][j], rings[r + 1][i])
	var tris := Geometry2D.triangulate_polygon(pts)
	for side in [0, 3]:
		for k in range(0, tris.size(), 3):
			var order := [0, 1, 2] if side == 0 else [0, 2, 1]
			for o in order:
				st.add_vertex(rings[side][tris[k + o]])
	st.generate_normals()
	if not _twosided.has(material):
		var m := material.duplicate() as StandardMaterial3D
		m.cull_mode = BaseMaterial3D.CULL_DISABLED
		_twosided[material] = m
	mesh(st.commit(), Vector3.ZERO, _twosided[material], root)

func lamp(p: Vector3) -> void:
	box(p + Vector3(0, 2.6, 0), Vector3(0.14, 5.2, 0.14), mat("concrete", 1.0), true)
	var dx := -signf(p.x) * 0.5
	box(p + Vector3(dx, 5.15, 0), Vector3(1.1, 0.08, 0.08), mat("metal"))
	box(p + Vector3(dx * 2, 5.08, 0), Vector3(0.35, 0.14, 0.25), flat(Color(1.0, 0.7, 0.35), 1, 3.0))
	omni(p + Vector3(dx * 2, 4.8, 0), Color(1.0, 0.68, 0.35), 2.2, 11)

## Ель из настоящих фотографических веток (фото: ez-tree, MIT). festive — новогодняя.
func fir(p: Vector3, festive: bool) -> void:
	var h := 6.4 if festive else randf_range(3.6, 5.6)
	var base := h * 0.13
	var trunk := CylinderMesh.new()
	trunk.top_radius = 0.02
	trunk.bottom_radius = h * 0.035
	trunk.height = h * 0.93
	trunk.radial_segments = 10
	mesh(trunk, p + Vector3(0, h * 0.465, 0), mat("bark", 0.9, Color(0.75, 0.65, 0.55)))
	var n := Node3D.new()
	n.position = p
	add_child(n)
	collide(n, Vector3(0.5, 1.6, 0.5), Vector3(0, 0.8, 0))
	var green: Array = []
	var snowy: Array = []
	var tiers := 20 if festive else 14
	for t in tiers:
		var f := float(t) / (tiers - 1)
		var y := base + f * (h - base - 0.45)
		var ln := lerpf(h * 0.38, 0.38, pow(f, 0.92))
		var count := int(lerpf(11, 6, f))
		for i in count:
			var a := i * TAU / count + t * 0.9 + randf_range(-0.2, 0.2)
			var l := ln * randf_range(0.85, 1.12)
			var dir := Vector3(cos(a), lerpf(-0.12, 0.45, f * f), sin(a)).normalized()
			var side := dir.cross(Vector3.UP).normalized()
			var up := side.cross(dir).normalized()
			side = side.rotated(dir, randf_range(-0.4, 0.4))
			up = side.cross(dir).normalized()
			var x := Transform3D(Basis(dir * l, up * l, side * l), p + Vector3(0, y + randf_range(-0.08, 0.08), 0))
			(snowy if randf() < 0.4 else green).append(x)
	for k in 7:   # верхушка
		var a := k * TAU / 7
		var d := Vector3(cos(a) * 0.3, 1.0, sin(a) * 0.3).normalized()
		var side := d.cross(Vector3(cos(a), 0, sin(a))).normalized()
		snowy.append(Transform3D(Basis(d * 0.85, side.cross(d).normalized() * 0.85, side * 0.6), p + Vector3(0, h - 0.75, 0)))
	var card := _bough()
	scatter(card, decal_mat("fir", Color(0.82, 0.92, 0.9), true), green)
	scatter(card, decal_mat("fir_snow", Color(0.88, 0.95, 0.95), true), snowy)
	if not festive:
		return
	var cols := [Color(0.9, 0.05, 0.08), Color(1.0, 0.72, 0.15), Color(0.15, 0.4, 1.0), Color(0.85, 0.85, 0.9)]
	var balls: Array = [[], [], [], []]
	var bulbs: Array = [[], [], [], []]
	for i in 90:
		var f := pow(randf(), 1.3) * 0.9
		var a := randf() * TAU
		var r := lerpf(h * 0.36, 0.3, f) * 0.86
		balls[i % 4].append(Transform3D(Basis(), p + Vector3(cos(a) * r, base + f * (h - base) - 0.2, sin(a) * r)))
	for i in 260:   # гирлянда спиралью
		var f := i / 260.0
		var a := f * TAU * 7.0
		var r := lerpf(h * 0.37, 0.2, f)
		bulbs[i % 4].append(Transform3D(Basis(), p + Vector3(cos(a) * r, base + f * (h - base - 0.3) - 0.12 + 0.05 * sin(i * 0.9), sin(a) * r)))
	var ball := SphereMesh.new()
	ball.radius = 0.11
	ball.height = 0.22
	var bulb := SphereMesh.new()
	bulb.radius = 0.035
	bulb.height = 0.07
	bulb.radial_segments = 6
	bulb.rings = 3
	for c in 4:
		scatter(ball, flat(cols[c], 0.12, 0.35, 0.75), balls[c])
		scatter(bulb, flat(cols[c], 1.0, 3.5), bulbs[c])
	for i in 10:   # красная звезда
		var ray := PrismMesh.new()
		ray.size = Vector3(0.22, 0.42, 0.1)
		if i < 5:
			var a := i * TAU / 5
			mesh(ray, p + Vector3(-sin(a) * 0.24, h + 0.12 + cos(a) * 0.24, 0), flat(Color(1.0, 0.1, 0.08), 0.3, 2.5), null, Vector3(0, 0, a))
	omni(p + Vector3(0, h + 0.3, 0.5), Color(1, 0.3, 0.2), 1.5, 5)
	for a in [0.4, 2.5, 4.4]:
		omni(p + Vector3(cos(a) * 2.6, 2.2, sin(a) * 2.6), [Color(1, 0.65, 0.35), Color(0.5, 0.7, 1), Color(1, 0.5, 0.6)][int(a) % 3], 1.3, 7)
	for i in 7:   # подарки
		var a := i * 0.95 + 0.3
		var sz := Vector3(randf_range(0.3, 0.55), randf_range(0.22, 0.4), randf_range(0.3, 0.5))
		var q2 := p + Vector3(cos(a) * 1.55, sz.y / 2, sin(a) * 1.55)
		box(q2, sz, flat(cols[i % 4].darkened(0.25), 0.4))
		box(q2, Vector3(sz.x + 0.01, sz.y + 0.01, 0.07), flat(Color(0.9, 0.85, 0.6), 0.3))
		box(q2, Vector3(0.07, sz.y + 0.012, sz.z + 0.01), flat(Color(0.9, 0.85, 0.6), 0.3))

static var _bough_mesh: ArrayMesh
## Изогнутая лапа: провисает и чуть загибает кончик, в поперечнике «домиком».
func _bough() -> ArrayMesh:
	if _bough_mesh:
		return _bough_mesh
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	var pt := func(u: float, v: float):
		var w := (v - 0.5)
		st.set_uv(Vector2(u, v))
		st.set_normal(Vector3(0, 1, w * 0.6).normalized())
		st.add_vertex(Vector3(u, -0.28 * sin(u * PI * 0.8) + 0.1 * u * u - absf(w) * 0.22, w * 0.95))
	for i in 5:
		for j in 2:
			var u0 := i / 5.0
			var u1 := (i + 1) / 5.0
			var v0 := j / 2.0
			var v1 := (j + 1) / 2.0
			for q in [[u0, v0], [u1, v0], [u1, v1], [u0, v0], [u1, v1], [u0, v1]]:
				pt.call(q[0], q[1])
	st.generate_tangents()
	_bough_mesh = st.commit()
	return _bough_mesh

func garage(p: Vector3) -> void:
	for i in 3:
		var q := p + Vector3(0, 0, -i * 3.4)
		box(q + Vector3(0, 1.25, 0), Vector3(4, 2.5, 3.3), mat("brick", 0.6), true)
		box(q + Vector3(2.02, 1.05, 0), Vector3(0.08, 2.1, 2.6), mat("metal", 0.6, Color(0.6, 0.35, 0.3) if i != 1 else Color(0.4, 0.5, 0.6)))
		box(q + Vector3(0, 2.6, 0), Vector3(4.2, 0.2, 3.35), mat("snow", 0.4))

func swing(p: Vector3) -> void:
	var m := mat("metal", 1.0, Color(0.9, 0.4, 0.3))
	for x in [-1.4, 1.4]:
		box(p + Vector3(x, 1.2, 0), Vector3(0.1, 2.4, 0.1), m, true)
	box(p + Vector3(0, 2.4, 0), Vector3(2.9, 0.1, 0.1), m)
	for x in [-0.6, 0.6]:
		for d in [-0.25, 0.25]:
			box(p + Vector3(x + d, 1.5, 0), Vector3(0.025, 1.8, 0.025), flat(Color(0.25, 0.25, 0.28), 0.4, 0, 0.8))
		box(p + Vector3(x, 0.6, 0), Vector3(0.6, 0.06, 0.26), mat("wood"))

func sandbox(p: Vector3) -> void:
	for i in 4:
		var q := box(p + Vector3(0, 0.15, 0) + Vector3(0, 0, 1.2).rotated(Vector3.UP, i * PI / 2), Vector3(2.5, 0.3, 0.12), mat("wood", 1.0, Color(0.6, 0.8, 1.0)))
		q.rotation.y = i * PI / 2

func bench(p: Vector3, yaw: float) -> void:
	var r := Node3D.new()
	r.position = p
	r.rotation.y = yaw
	add_child(r)
	for i in 3:
		box(Vector3(0, 0.5, -0.16 + i * 0.16), Vector3(1.7, 0.05, 0.13), mat("wood", 1.0), false, r)
		box(Vector3(0, 0.68 + i * 0.16, -0.28), Vector3(1.7, 0.13, 0.05), mat("wood", 1.0), false, r)
	for x in [-0.7, 0.7]:
		box(Vector3(x, 0.25, 0), Vector3(0.08, 0.5, 0.45), mat("concrete"), false, r)
	collide(r, Vector3(1.7, 1, 0.6), Vector3(0, 0.5, 0))

func kiosk(p: Vector3) -> void:
	box(p + Vector3(0, 1.3, 0), Vector3(2.6, 2.6, 3.2), mat("metal", 0.7, Color(0.55, 0.7, 0.9)), true)
	box(p + Vector3(-1.32, 1.5, 0), Vector3(0.06, 1.1, 2.4), flat(Color(1.0, 0.85, 0.55), 0.3, 0.8))
	for i in 7:
		for j in 2:
			box(p + Vector3(-1.37, 1.15 + j * 0.45, -1.0 + i * 0.33), Vector3(0.08, 0.3, 0.13), flat(Color.from_hsv((randi() % 8) / 8.0, 0.7, 0.7), 0.2))
	box(p + Vector3(-1.4, 0.92, 0), Vector3(0.25, 0.07, 2.6), mat("metal"))
	label("КИОСК «ОКЕАН»\nкруглосуточно", p + Vector3(-1.34, 2.35, 0), 52, Color(1, 0.9, 0.3), null, -PI / 2)
	omni(p + Vector3(-2, 1.9, 0), Color(1, 0.8, 0.5), 2.0, 7)

func bus_stop(p: Vector3) -> void:
	box(p + Vector3(-0.8, 1.2, 0), Vector3(0.1, 2.4, 4), mat("concrete", 0.6, Color(0.7, 0.85, 1)), true)
	box(p + Vector3(0, 2.45, 0), Vector3(1.9, 0.12, 4.2), mat("metal"))
	label("ост. «Улица Тихая»\nавт. 31, 49", p + Vector3(-0.72, 1.6, 0), 40, Color(0.1, 0.1, 0.15), null, PI / 2)
	bench(p + Vector3(-0.35, 0, 0), PI / 2)

func bay(p: Vector3) -> void:
	# море и корабли справа от дороги
	box(p + Vector3(85, 0.02, -10), Vector3(110, 0.02, 90), flat(Color(0.03, 0.06, 0.1), 0.08, 0.0, 0.7))
	for i in 3:
		var q := p + Vector3(45 + i * 22, 0, -30 + i * 24)
		box(q + Vector3(0, 1.5, 0), Vector3(5, 3, 18), flat(Color(0.12, 0.08, 0.08)))
		box(q + Vector3(0, 4.5, 5), Vector3(4, 3, 4), flat(Color(0.6, 0.62, 0.65)))
		box(q + Vector3(0, 7, -3), Vector3(0.25, 8, 0.25), flat(Color(0.3, 0.3, 0.3)))
		for k in 5:
			box(q + Vector3(-2.6, 2.2, -6 + k * 3), Vector3(0.1, 0.25, 0.4), flat(Color(1, 0.8, 0.4), 1, 3))
	for i in 24:   # перила набережной
		box(p + Vector3(24, 0.55, -30 + i * 2.0), Vector3(0.08, 1.1, 0.08), mat("metal"))

## Заброшенное общежитие (прообраз — Борисенко, 102а в районе Тихой):
## пятиэтажка из белого кирпича с обрушенным углом.
func school() -> void:
	var c := Vector3(0, 0, -171)
	var br := mat("silicate", 0.4, Color(0.82, 0.8, 0.76))
	var wood := mat("wood", 1.0, Color(0.4, 0.33, 0.27))
	var black := flat(Color(0.006, 0.007, 0.01), 1.0)
	var glass := flat(Color(0.03, 0.045, 0.07), 0.05, 0.0, 0.8)
	seed(102)
	box(c + Vector3(4, 7.3, 0), Vector3(26, 14.6, 10), br, true)
	box(c + Vector3(4, 14.7, 0), Vector3(26.4, 0.25, 10.4), mat("concrete", 0.5))
	box(c + Vector3(4, 14.9, 0), Vector3(26.2, 0.18, 10.2), mat("snow", 0.3))
	box(c + Vector3(4, 0.4, 0), Vector3(26.2, 0.8, 10.2), mat("concrete", 0.5, Color(0.55, 0.52, 0.5)))
	for f in 5:
		for i in range(1, 11):
			var x := -9.0 + i * 2.5
			var y := 2.2 + f * 2.8
			if f == 0 and (i == 3 or i == 8):
				continue
			var kind := randi() % 6
			box(c + Vector3(x, y, 5.03), Vector3(1.4, 1.65, 0.06), wood)
			box(c + Vector3(x, y, 5.07), Vector3(1.22, 1.47, 0.04), glass if kind == 5 else black)
			box(c + Vector3(x, y - 0.9, 5.12), Vector3(1.6, 0.09, 0.22), mat("concrete", 1.0))
			if kind != 2:   # остатки переплёта
				var v := box(c + Vector3(x - 0.1, y - (0.0 if kind > 2 else 0.35), 5.11), Vector3(0.07, 1.47 if kind > 2 else 0.8, 0.03), wood)
				v.rotation.z = 0.0 if kind > 2 else randf_range(-0.4, 0.4)
				box(c + Vector3(x, y + 0.3, 5.11), Vector3(1.22, 0.06, 0.03), wood)
			if kind == 1:
				for k in 2:
					var bd := box(c + Vector3(x, y - 0.3 + k * 0.55, 5.15), Vector3(1.55, 0.2, 0.05), mat("wood", 1.5))
					bd.rotation.z = randf_range(-0.35, 0.35)
			if (i * 3 + f) % 7 == 2 and f > 0:   # ржавые балконы
				box(c + Vector3(x, y - 1.05, 5.6), Vector3(1.9, 0.14, 1.1), mat("concrete", 0.8))
				for k in 9:
					box(c + Vector3(x - 0.9 + k * 0.225, y - 0.55, 6.1), Vector3(0.035, 0.9, 0.035), mat("metal", 1.5, Color(0.8, 0.5, 0.35)))
				box(c + Vector3(x, y - 0.1, 6.1), Vector3(1.9, 0.06, 0.06), mat("metal", 1.5, Color(0.8, 0.5, 0.35)))
	_collapse(c)
	# трещины от обрушенного угла
	for crack in [[-8.4, 13.8, 16], [-6.2, 11.0, 12], [-7.8, 6.5, 10]]:
		var q := Vector2(crack[0], crack[1])
		for k in int(crack[2]):
			var to := q + Vector2(randf_range(-0.15, 0.55), -randf_range(0.2, 0.7))
			var seg := box(c + Vector3((q.x + to.x) / 2, (q.y + to.y) / 2, 5.025), Vector3(q.distance_to(to), 0.035, 0.012), black)
			seg.rotation.z = (to - q).angle()
			q = to
	# крыльцо и дверь
	box(c + Vector3(-1, 1.4, 5.1), Vector3(2.4, 2.8, 0.12), mat("wood", 0.8, Color(0.5, 0.4, 0.35)))
	box(c + Vector3(-1, 3.1, 5.9), Vector3(3.6, 0.18, 1.8), mat("concrete", 0.7))
	box(c + Vector3(-1, 3.25, 5.9), Vector3(3.5, 0.14, 1.7), mat("snow", 0.6))
	for k in 5:
		box(c + Vector3(-1, 0.5 + k * 0.5, 5.22), Vector3(2.3, 0.07, 0.05), mat("metal"))
	label("ОБЩЕЖИТИЕ № 7", c + Vector3(-1, 3.75, 5.2), 88, Color(0.16, 0.14, 0.13))
	box(c + Vector3(1.75, 2.0, 5.05), Vector3(1.5, 0.55, 0.05), flat(Color(0.08, 0.16, 0.45)))
	label("ул. Борисенко\n102а", c + Vector3(1.75, 2.0, 5.09), 34, Color.WHITE)
	# низкое окно, через которое лезут
	box(c + Vector3(11.5, 1.9, 5.07), Vector3(1.5, 1.4, 0.05), flat(Color(0.0, 0.0, 0.0), 1.0))
	window_board = box(c + Vector3(11.5, 1.25, 5.2), Vector3(1.7, 0.1, 0.25), mat("wood", 1.0))
	for i in 46:   # потёки и плесень
		var big := randf_range(1.2, 3.2)
		quad(c + Vector3(randf_range(-7.5, 15.5), randf_range(0.8, 13.0), 5.012 + i * 0.0002), Vector2(big, big * randf_range(1.0, 1.9)), decal_mat("stain" if i % 3 else "mold", Color(1, 1, 1, 0.8)))
	for p in [Vector3(5, 0, 6.6), Vector3(15, 0, 7.5), Vector3(1.8, 0, 6.6)]:
		_heap(c + p, 22, 0.9)
	label("НЕ ХОДИ", c + Vector3(-5.2, 1.5, 5.2), 130, Color(0.55, 0.06, 0.04)).rotation.z = 0.08
	label("6:07", c + Vector3(6.2, 3.55, 5.2), 150, Color(0.6, 0.07, 0.04)).rotation.z = -0.1
	randomize()
	omni(c + Vector3(-1, 4.5, 8), Color(0.45, 0.55, 0.8), 1.0, 14)
	omni(c + Vector3(-13, 6.0, 9), Color(0.5, 0.6, 0.85), 1.2, 14)

## Обрушенный угол: видны комнаты с обоями, свисающие плиты, арматура и завал.
func _collapse(c: Vector3) -> void:
	var br := mat("silicate", 0.4, Color(0.78, 0.76, 0.72))
	var slab := mat("concrete", 0.6, Color(0.75, 0.72, 0.68))
	var rust := mat("metal", 2.0, Color(0.75, 0.45, 0.3))
	box(c + Vector3(-13, 7.0, -4.8), Vector3(8, 14.0, 0.4), mat("wall_green", 0.35, Color(0.65, 0.62, 0.55)), true)
	box(c + Vector3(-13, 7.0, -5.1), Vector3(8.2, 14.1, 0.25), br)
	var reach_x := [8.0, 5.6, 4.4, 2.6, 1.8]
	for f in 5:
		var y := 2.9 + f * 2.8
		var w: float = reach_x[f]
		box(c + Vector3(-9 - w / 2, y, -0.2), Vector3(w, 0.24, 9.4), slab)
		box(c + Vector3(-9.06, y - 1.4, -0.2), Vector3(0.12, 2.6, 9.4), mat("wall_blue" if f % 2 else "wall_green", 0.35, Color(0.7, 0.66, 0.6)))
		var hang := box(c + Vector3(-9 - w - 0.5, y - 0.55, randf_range(-1, 2)), Vector3(1.5, 0.18, randf_range(2.5, 5.0)), slab)
		hang.rotation.z = randf_range(0.6, 1.0)
		for k in 9:   # арматура
			var rod := box(c + Vector3(-9 - w - randf_range(0.1, 0.5), y - randf_range(0.0, 0.4), -4.0 + k * 1.05), Vector3(randf_range(0.5, 1.2), 0.035, 0.035), rust)
			rod.rotation = Vector3(0, randf_range(-0.4, 0.4), randf_range(0.2, 1.1))
		for k in 7:   # рваный край стены
			var bx := -9.0 - randf_range(0.0, 0.9)
			box(c + Vector3(bx, y - 2.6 + k * 0.38, 4.85), Vector3(randf_range(0.3, 1.2), 0.3, 0.32), br)
		if f in [1, 2]:   # мебель, оставшаяся в комнатах
			box(c + Vector3(-10.4, y + 0.45, -3.0), Vector3(1.6, 0.5, 0.8), mat("fabric", 2.0, Color(0.35, 0.2, 0.18)))
			box(c + Vector3(-9.6, y + 1.0, -4.0), Vector3(0.9, 1.8, 0.5), mat("wood", 1.5))
	_heap(c + Vector3(-12.5, 0, 2.0), 260, 2.6)
	_heap(c + Vector3(-15.5, 0, 5.0), 60, 1.2)
	for k in 5:
		var big := box(c + Vector3(randf_range(-16, -10), randf_range(0.5, 1.8), randf_range(0.5, 5.0)), Vector3(randf_range(1.6, 3.4), 0.25, randf_range(1.2, 2.4)), slab)
		big.rotation = Vector3(randf_range(-0.5, 0.5), randf() * TAU, randf_range(-0.6, 0.6))
	var n := Node3D.new()
	n.position = c
	add_child(n)
	collide(n, Vector3(7.5, 3, 9), Vector3(-13, 1.5, 1.0))

func _heap(at: Vector3, count: int, spread: float) -> void:
	var brick_mat := mat("silicate", 1.2, Color(0.72, 0.68, 0.64))
	var wood := mat("wood", 1.5, Color(0.5, 0.42, 0.36))
	for k in count:
		var off := Vector3(randfn(0, spread), 0, randfn(0, spread * 0.6))
		var top := maxf(0.0, 1.0 - Vector2(off.x, off.z).length() / (spread * 2.2)) * spread * 0.75
		var m := box(at + off + Vector3(0, randf_range(0.05, 0.1 + top), 0),
			Vector3(randf_range(0.2, 0.8), randf_range(0.12, 0.26), randf_range(0.15, 0.45)), wood if k % 6 == 0 else brick_mat)
		m.rotation = Vector3(randf_range(-0.6, 0.6), randf() * TAU, randf_range(-0.6, 0.6))

## ТЭЦ-2 — её полосатые трубы видно со всей Тихой.
func chimneys() -> void:
	for a in [[-52.0, -250.0, 62.0], [-34.0, -268.0, 70.0], [62.0, -262.0, 55.0]]:
		for k in 7:
			var cm := CylinderMesh.new()
			cm.top_radius = 2.0 - (k + 1) * 0.11
			cm.bottom_radius = 2.0 - k * 0.11
			cm.height = a[2] / 7
			mesh(cm, Vector3(a[0], a[2] / 14 + k * a[2] / 7, a[1]), far_mat(Color(0.45, 0.07, 0.06) if k % 2 == 0 else Color(0.5, 0.5, 0.55)))
		box(Vector3(a[0], a[2] + 0.4, a[1]), Vector3(0.6, 0.6, 0.6), flat(Color(1, 0.1, 0.05), 1.0, 5.0))
		for k in 9:   # дым по ветру
			var sm := SphereMesh.new()
			sm.radius = 2.2 + k * 0.8
			sm.height = sm.radius * 1.5
			sm.radial_segments = 12
			sm.rings = 6
			mesh(sm, Vector3(a[0] + k * 4.5, a[2] + 2 + k * 2.2, a[1]), far_mat(Color(0.3, 0.3, 0.38, 0.5 - k * 0.045)))

func far_mat(col: Color) -> StandardMaterial3D:
	var key := "far|%s" % col
	if not _mats.has(key):
		var m := flat(col, 1.0).duplicate() as StandardMaterial3D
		m.disable_fog = true
		m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		m.albedo_color = col.darkened(0.35)
		m.albedo_color.a = col.a
		_mats[key] = m
	return _mats[key]

func make_crate(p: Vector3) -> Node3D:
	var r := Node3D.new()
	r.position = p
	add_child(r)
	box(Vector3(0, 0.35, 0), Vector3(0.75, 0.7, 0.75), mat("wood", 1.4), false, r)
	for y in [0.04, 0.66]:
		box(Vector3(0, y, 0), Vector3(0.8, 0.08, 0.8), mat("wood", 2.0, Color(0.7, 0.6, 0.5)), false, r)
	return r

# ── наполнение города
func city() -> void:
	for h in [[-42, 20, 24, 9, "panel", PI / 2], [-42, -14, 30, 5, "panel3", PI / 2], [-42, -52, 24, 9, "panel2", PI / 2],
			[-42, -88, 30, 5, "panel", PI / 2], [-42, -125, 26, 9, "panel3", PI / 2], [-26, 40, 20, 5, "panel2", PI],
			[24, 40, 18, 9, "panel", PI], [39, 12, 30, 9, "panel2", -PI / 2], [39, -24, 24, 5, "panel3", -PI / 2]]:
		house(Vector3(h[0], 0, h[1]), h[2], h[3], h[4], h[5], true)
	# машины во дворах и вдоль домов
	var paint := [Color(0.55, 0.1, 0.08), Color(0.85, 0.86, 0.88), Color(0.1, 0.2, 0.4), Color(0.2, 0.33, 0.22), Color(0.75, 0.65, 0.4), Color(0.05, 0.05, 0.06)]
	var spots := [[-33, 12], [-33, 3], [-34, -20], [-33, -47], [-34, -58], [-33, -95], [-34, -122], [-12, -44], [-12, -68], [12, -96], [13, -128], [14, 24], [-14, 30]]
	for i in spots.size():
		car(["zhiguli", "japan", "volga", "japan", "buhanka"][i % 5], Vector3(spots[i][0], 0, spots[i][1]), (PI / 2 if i % 3 else 0.1), paint[i % paint.size()])
	# гаражи-ракушки и помойки
	for z in [-68, -72, -76, -80]:
		box(Vector3(-31, 1.0, z), Vector3(3.6, 2.0, 3.4), mat("metal", 0.5, Color(0.55, 0.5, 0.45)), true)
		box(Vector3(-31, 2.1, z), Vector3(3.8, 0.18, 3.5), mat("snow", 0.4))
	for p in [Vector3(-14, 0, -18), Vector3(-34, 0, -36), Vector3(14, 0, -76), Vector3(-34, 0, 30), Vector3(14, 0, -132)]:
		dumpster(p)
	# теплотрасса — владивостокские трубы
	for z in range(-140, -22, 8):
		box(Vector3(-24.5, 1.0, z), Vector3(0.4, 2.0, 0.4), mat("concrete", 1.0), false)
		for o in [-0.35, 0.35]:
			var cm := CylinderMesh.new()
			cm.top_radius = 0.28
			cm.bottom_radius = 0.28
			cm.height = 8.0
			if z > -70 and z < -55 or z < -118:
				continue
			mesh(cm, Vector3(-24.5 + o, 2.2, z), mat("metal", 0.8, Color(0.75, 0.72, 0.66)), null, Vector3(PI / 2, 0, 0))
	# столбы с проводами
	for i in 11:
		var z := 16.0 - i * 15
		box(Vector3(-11.5, 4, z), Vector3(0.22, 8, 0.22), mat("wood", 1.0, Color(0.5, 0.45, 0.4)), true)
		box(Vector3(-11.5, 7.7, z), Vector3(1.4, 0.1, 0.1), mat("wood", 1.0))
		for o in [-0.6, 0.0, 0.6]:
			box(Vector3(-11.5 + o, 7.6, z - 7.5), Vector3(0.015, 0.015, 15), flat(Color(0.02, 0.02, 0.02)))
	# берёзы и кусты
	seed(1997)
	for i in 70:
		var x := randf_range(-50, -14) if i % 3 else randf_range(11, 27)
		var z := randf_range(-140, 32)
		var c := Vector2i(roundi(x), roundi(z))
		if astar.region.has_point(c) and not astar.is_point_solid(c) and not (x > -9 and x < 9) and not (x > 22 and z < -30 and z > -140):
			birch(Vector3(x, 0, z))
	randomize()
	# магазин, телефон, детская площадка, выбивалка, снеговик
	box(Vector3(-17, 1.7, -58), Vector3(5, 3.4, 10), mat("brick", 0.6, Color(1, 0.9, 0.8)), true)
	box(Vector3(-17, 3.5, -58), Vector3(5.4, 0.2, 10.4), mat("snow", 0.3))
	for z in [-61, -58, -55]:
		box(Vector3(-14.48, 1.6, z), Vector3(0.06, 1.5, 2.2), flat(Color(1.0, 0.82, 0.5), 0.3, 0.9))
		for k in 3:
			box(Vector3(-14.42, 1.6, z - 0.7 + k * 0.7), Vector3(0.05, 1.5, 0.06), flat(Color(0.25, 0.18, 0.12)))
	label("ПРОДУКТЫ", Vector3(-14.4, 2.9, -58), 120, Color(1.0, 0.25, 0.2), null, PI / 2)
	label("С НОВЫМ 1997 ГОДОМ!", Vector3(-14.4, 2.45, -58), 52, Color(1.0, 0.9, 0.4), null, PI / 2)
	omni(Vector3(-13, 2.5, -58), Color(1, 0.75, 0.45), 2.0, 9)
	box(Vector3(11, 1.1, -30), Vector3(0.9, 2.2, 0.9), mat("metal", 1.0, Color(0.3, 0.55, 0.9)), true)
	label("ТЕЛЕФОН", Vector3(10.53, 2.0, -30), 30, Color.WHITE, null, -PI / 2)
	swing(Vector3(-33, 0, 22))
	sandbox(Vector3(-30, 0, 16))
	for p in [Vector3(-16, 0, 22), Vector3(-33, 0, -108)]:   # горка
		for k in 8:
			box(p + Vector3(0, 0.15 + k * 0.2, k * 0.35), Vector3(1.0, 0.1, 0.4), mat("metal", 1.0, Color(0.9, 0.35, 0.2)))
		for k in 7:
			box(p + Vector3(0, 0.25 + k * 0.22, 4.2 - k * 0.2), Vector3(0.7, 0.06, 0.12), mat("metal"))
		var n := Node3D.new()
		n.position = p
		add_child(n)
		collide(n, Vector3(1.1, 1.6, 4.4), Vector3(0, 0.8, 2.1))
	for x in [15.0, 18.0]:
		box(Vector3(x, 1.0, 8), Vector3(0.1, 2.0, 0.1), mat("metal"), true)
	box(Vector3(16.5, 2.0, 8), Vector3(3.0, 0.08, 0.08), mat("metal"))
	box(Vector3(16.5, 1.45, 8.05), Vector3(2.2, 1.1, 0.05), mat("fabric", 2.0, Color(0.5, 0.12, 0.1)))
	var snowman := Vector3(-6, 0, 21)
	for b in [[0.5, 0.45], [0.35, 1.12], [0.24, 1.62]]:
		var sm := SphereMesh.new()
		sm.radius = b[0]
		sm.height = b[0] * 2
		mesh(sm, snowman + Vector3(0, b[1], 0), mat("snow", 0.8))
	box(snowman + Vector3(0, 1.62, -0.3), Vector3(0.06, 0.06, 0.22), flat(Color(0.95, 0.45, 0.05)))
	box(snowman + Vector3(0, 1.92, 0), Vector3(0.34, 0.24, 0.34), flat(Color(0.5, 0.52, 0.55), 0.3, 0, 0.9))
	# конфетти и гильзы от хлопушек после праздника
	var bits := [[], [], []]
	for i in 900:
		var centre: Vector3 = [Vector3(0, 0, 14), Vector3(-10, 0, -58), Vector3(-33, 0, 12), Vector3(6, 0, -46)][i % 4]
		var q := centre + Vector3(randfn(0, 2.6), 0.02, randfn(0, 2.6))
		bits[i % 3].append(Transform3D(Basis(Vector3.UP, randf() * TAU), q))
	var bm := BoxMesh.new()
	bm.size = Vector3(0.06, 0.006, 0.035)
	for c in 3:
		scatter(bm, flat([Color(0.9, 0.1, 0.2), Color(1, 0.8, 0.1), Color(0.1, 0.7, 0.4)][c], 0.8), bits[c])
	# салют над сопками
	for f in [[-70, 48, -260, Color(1, 0.3, 0.3)], [40, 62, -280, Color(0.4, 0.8, 1)], [110, 40, -250, Color(1, 0.85, 0.3)]]:
		var rays: Array = []
		for i in 90:
			var d := Vector3(randfn(0, 1), randfn(0, 1), randfn(0, 0.4)).normalized()
			rays.append(Transform3D(Basis(), Vector3(f[0], f[1], f[2]) + d * randf_range(5, 11)))
		var dot := BoxMesh.new()
		dot.size = Vector3.ONE * 0.45
		scatter(dot, flat(f[3], 1.0, 3.0), rays)
	# прохожие после праздника
	for a in [["woman", -12.5, -55.0, 1.6, "idle"], ["man", -12.6, -61.0, 1.5, "wave"], ["man", 7.0, -27.0, -1.6, "idle"], ["woman", -29.0, 10.0, 1.2, "walk"]]:
		var who := Person.make(a[0])
		who.position = Vector3(a[1], 0, a[2])
		who.rotation.y = a[3]
		add_child(who)
		who.play("idle" if a[4] == "walk" else a[4])

func dumpster(p: Vector3) -> void:
	for i in 2:
		var q := p + Vector3(0, 0, i * 1.5)
		box(q + Vector3(0, 0.65, 0), Vector3(1.1, 1.1, 1.3), mat("metal", 1.0, Color(0.35, 0.5, 0.35)), true)
		for k in 7:
			var sm := SphereMesh.new()
			sm.radius = randf_range(0.14, 0.3)
			sm.height = sm.radius * 1.6
			mesh(sm, q + Vector3(randf_range(-0.35, 0.35), 1.2, randf_range(-0.45, 0.45)), flat([Color(0.05, 0.05, 0.06), Color(0.4, 0.35, 0.25), Color(0.25, 0.3, 0.4)][k % 3], 0.6))
	for k in 16:
		var m := box(p + Vector3(randf_range(-1.6, 1.6), 0.05, randf_range(-1.2, 2.6)), Vector3(randf_range(0.08, 0.4), 0.06, randf_range(0.08, 0.3)), mat("wood", 2.0, Color(0.8, 0.7, 0.55)))
		m.rotation.y = randf() * TAU

func birch(p: Vector3) -> void:
	var h := randf_range(4.0, 7.0)
	box(p + Vector3(0, h / 2, 0), Vector3(0.18, h, 0.18), flat(Color(0.72, 0.72, 0.7), 0.9))
	for k in 7:
		box(p + Vector3(0, randf_range(0.4, h - 0.5), 0), Vector3(0.19, 0.07, 0.19), flat(Color(0.05, 0.05, 0.05)))
	for k in 12:
		var y := randf_range(h * 0.45, h)
		var a := randf() * TAU
		var l := randf_range(0.7, 1.8)
		var d := Vector3(cos(a), randf_range(0.4, 1.2), sin(a)).normalized()
		var m := box(p + Vector3(0, y, 0) + d * l / 2, Vector3(0.035, 0.035, l), flat(Color(0.16, 0.13, 0.11)))
		m.basis = Basis.looking_at(d)
	var n := Node3D.new()
	n.position = p
	add_child(n)
	collide(n, Vector3(0.3, 1.6, 0.3), Vector3(0, 0.8, 0))

## Проезжая часть с колеями, тротуары, бордюры, переход, ограды, гирлянды через дорогу.
func street() -> void:
	var asphalt := mat("road", 1.0)
	var road := decal_mat_road()
	var pm := PlaneMesh.new()
	pm.size = Vector2(8, 16)
	for i in 10:
		mesh(pm, Vector3(0, 0.012, 2.0 - i * 16.0), road)
	var curb := mat("concrete", 1.0, Color(0.8, 0.82, 0.88))
	for sx in [-1, 1]:
		for i in 20:
			var z := 6.0 - i * 8.0
			if z < -4.0:
				box(Vector3(sx * 4.15, 0.07, z), Vector3(0.26, 0.14, 7.9), curb)
				box(Vector3(sx * 5.9, 0.018, z), Vector3(3.2, 0.012, 8.0), mat("walk", 0.4))
		# сугробы за бордюром: длинные, неровные
		var z := -10.0
		while z > -140.0:
			if not (z < -42 and z > -64) and not (z < -18 and z > -40 and randf() < 0.3):
				var sm := SphereMesh.new()
				sm.radius = 0.5
				sm.height = 1.0
				sm.radial_segments = 14
				sm.rings = 7
				var m := mesh(sm, Vector3(sx * 4.75, 0.0, z), mat("snow", 0.35))
				m.scale = Vector3(randf_range(0.8, 1.3), randf_range(0.35, 0.75), randf_range(2.2, 4.0))
			z -= randf_range(1.8, 3.0)
	for i in 7:   # пешеходный переход у остановки
		box(Vector3(-3.0 + i * 1.0, 0.02, -53), Vector3(0.5, 0.008, 3.0), flat(Color(0.72, 0.72, 0.68)))
	# низкие крашеные оградки
	var green := mat("metal", 1.0, Color(0.45, 0.7, 0.55))
	for seg in [[-7.9, -8, -40], [7.9, -8, -40], [-7.9, -66, -96], [7.9, -50, -96]]:
		var z: float = seg[1]
		while z > seg[2]:
			box(Vector3(seg[0], 0.35, z), Vector3(0.06, 0.7, 0.06), green)
			for k in 3:
				box(Vector3(seg[0], 0.3, z - 0.5 - k * 0.5), Vector3(0.04, 0.5, 0.04), green)
			box(Vector3(seg[0], 0.62, z - 1.0), Vector3(0.05, 0.05, 2.0), green)
			z -= 2.0
	# гирлянды через улицу
	var cols := [Color(1, 0.25, 0.2), Color(1, 0.8, 0.2), Color(0.3, 1, 0.5), Color(0.3, 0.7, 1)]
	var bulbs: Array = [[], [], [], []]
	for z in [-20.0, -48.0, -76.0, -104.0]:
		box(Vector3(0, 5.0, z), Vector3(10, 0.015, 0.015), flat(Color(0.02, 0.02, 0.02)))
		for i in 34:
			var x := -5.0 + i * 0.3
			bulbs[i % 4].append(Transform3D(Basis(), Vector3(x, 4.95 - 0.45 * (1.0 - pow(x / 5.0, 2)), z)))
		box(Vector3(0, 4.55, z), Vector3(10, 0.012, 0.012), flat(Color(0.02, 0.02, 0.02)))
	var bulb := SphereMesh.new()
	bulb.radius = 0.06
	bulb.height = 0.12
	bulb.radial_segments = 6
	bulb.rings = 3
	for c in 4:
		scatter(bulb, flat(cols[c], 1.0, 3.0), bulbs[c])
	# дорожные знаки
	for a in [[4.5, -50.0, "ПЕРЕХОД"], [-4.5, -8.0, "40"], [4.5, -130.0, "ТУПИК"]]:
		box(Vector3(a[0], 1.2, a[1]), Vector3(0.08, 2.4, 0.08), mat("metal"), true)
		box(Vector3(a[0], 2.5, a[1]), Vector3(0.8, 0.7, 0.05), flat(Color(0.1, 0.25, 0.75), 0.4, 0.15))
		label(a[2], Vector3(a[0], 2.5, a[1] + 0.035), 40, Color.WHITE)
	bus(Vector3(-2.2, 0, -84), PI)

func decal_mat_road() -> StandardMaterial3D:
	if not _mats.has("road_uv"):
		var m := mat("road", 1.0).duplicate() as StandardMaterial3D
		m.uv1_triplanar = false
		m.uv1_world_triplanar = false
		m.uv1_scale = Vector3(1, 2, 1)
		_mats["road_uv"] = m
	return _mats["road_uv"]

## Рейсовый автобус № 31 с тёплым светом в салоне.
func bus(p: Vector3, yaw: float) -> void:
	var r := Node3D.new()
	r.position = p
	r.rotation.y = yaw
	add_child(r)
	var paint := flat(Color(0.78, 0.5, 0.08), 0.35, 0.0, 0.3)
	var cream := flat(Color(0.82, 0.78, 0.65), 0.4)
	box(Vector3(0, 0.95, 0), Vector3(2.4, 1.0, 8.6), paint, false, r)
	box(Vector3(0, 2.8, 0), Vector3(2.4, 0.35, 8.6), cream, false, r)
	box(Vector3(0, 3.02, 0), Vector3(2.2, 0.14, 8.2), mat("snow", 0.6), false, r)
	box(Vector3(0, 2.04, 0), Vector3(2.3, 1.18, 8.5), flat(Color(1.0, 0.78, 0.45), 0.2, 0.55), false, r)
	for i in 8:
		for x in [-1.18, 1.18]:
			box(Vector3(x, 2.04, -4.25 + i * 1.214), Vector3(0.07, 1.2, 0.12), cream, false, r)
	for x in [-1.05, 1.05]:
		for z in [-2.9, 2.7]:
			var t := CylinderMesh.new()
			t.top_radius = 0.48
			t.bottom_radius = 0.48
			t.height = 0.32
			mesh(t, Vector3(x, 0.48, z), flat(Color(0.03, 0.03, 0.03), 0.95), r, Vector3(0, 0, PI / 2))
		box(Vector3(x * 0.75, 0.75, 4.32), Vector3(0.32, 0.18, 0.04), flat(Color(1, 0.95, 0.8), 0.1, 1.5), false, r)
		box(Vector3(x * 0.8, 0.8, -4.32), Vector3(0.25, 0.16, 0.04), flat(Color(0.8, 0.05, 0.02), 0.2, 1.2), false, r)
	label("31  УЛ. ТИХАЯ", Vector3(0, 2.8, 4.32), 44, Color(0.1, 0.1, 0.1), r)
	collide(r, Vector3(2.4, 2.8, 8.6), Vector3(0, 1.4, 0))

## Таблички «ул. Тихая» на домах и столбах.
func signs() -> void:
	var blue := flat(Color(0.07, 0.14, 0.42), 0.5, 0.25)
	for a in [[-6.4, -2.0], [6.4, -34.0], [-6.4, -72.0], [6.4, -100.0], [-6.4, -138.0]]:
		box(Vector3(a[0], 1.25, a[1]), Vector3(0.08, 2.5, 0.08), mat("metal"), true)
		box(Vector3(a[0], 2.65, a[1]), Vector3(1.3, 0.42, 0.06), blue)
		label("ул. Тихая", Vector3(a[0], 2.65, a[1] + 0.035), 52, Color.WHITE)
		label("ул. Тихая", Vector3(a[0], 2.65, a[1] - 0.035), 52, Color.WHITE, null, PI)
