class_name Town
extends World
## Владивосток, 1 января 1997 года. Двор, улица, бухта, интернат.
var window_board: Node3D
var crate: Node3D
var ghost_window: Vector3 = Vector3(3.5, 4.6, -165.9)

func build(morning := false) -> void:
	setup_grid(-40, -172, 81, 200)
	var snow := mat("snow", 0.2)
	var g := PlaneMesh.new()
	g.size = Vector2(160, 240)
	mesh(g, Vector3(0, 0, -75), snow)
	var floor_body := Node3D.new()
	floor_body.position = Vector3(0, -0.5, -75)
	add_child(floor_body)
	var b := StaticBody3D.new()
	var cs := CollisionShape3D.new()
	var bs := BoxShape3D.new()
	bs.size = Vector3(200, 1, 260)
	cs.shape = bs
	b.add_child(cs)
	floor_body.add_child(b)
	# дорога
	box(Vector3(0, 0.005, -70), Vector3(7, 0.01, 130), mat("asphalt", 0.25))
	for i in range(0, 130, 6):
		box(Vector3(0, 0.015, -8 - i), Vector3(0.15, 0.01, 2.4), flat(Color(0.75, 0.75, 0.7)))
	for s in [-1, 1]:
		for i in range(0, 125, 3):   # сугробы вдоль дороги
			if (i > 39 and i < 51):
				continue
			var sm := SphereMesh.new()
			sm.radius = 0.8
			sm.height = 0.9
			var m := mesh(sm, Vector3(s * 4.4, 0, -9 - i), snow)
			m.scale = Vector3(0.8, randf_range(0.5, 1.0), randf_range(1.4, 2.2))
	# ── двор
	house(Vector3(-19, 0, 10), 24, 5, "panel", PI / 2, true)
	house(Vector3(19, 0, 10), 24, 5, "panel2", -PI / 2, true)
	house(Vector3(0, 0, 30), 30, 9, "panel3", PI, true)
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
	for i in range(-30, 31):
		if i == 9 or i == 10:
			continue     # дыра в заборе
		box(Vector3(i * 0.8, 0.9, -146), Vector3(0.72, 1.8 + 0.1 * (i % 3), 0.06), mat("wood", 0.7), true)
	box(Vector3(0, 1.5, -145.93), Vector3(48, 0.12, 0.06), mat("wood", 0.7))
	label("СТОЙ! ОПАСНАЯ ЗОНА", Vector3(-2, 1.4, -145.9), 60, Color(0.8, 0.1, 0.1))
	school()
	# границы
	wall(Vector3(-25, 2, -75), Vector3(1, 4, 220))
	wall(Vector3(25, 2, -75), Vector3(1, 4, 220))
	wall(Vector3(0, 2, 26.5), Vector3(50, 4, 1))
	for i in 11:   # сопки с огоньками
		var s := SphereMesh.new()
		s.radius = 60
		s.height = 120
		var x := -250.0 + i * 50
		var m := mesh(s, Vector3(x, -30 - (i % 3) * 7, -330 - (i % 2) * 30), flat(Color(0.09, 0.11, 0.16) if not morning else Color(0.35, 0.33, 0.42), 1.0))
		m.scale = Vector3(1, 0.8, 0.5)
		for k in 14:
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
	if doors:
		for x in [-w / 4, w / 4]:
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
	var m := material.duplicate() as StandardMaterial3D
	m.cull_mode = BaseMaterial3D.CULL_DISABLED
	mesh(st.commit(), Vector3.ZERO, m, root)

func lamp(p: Vector3) -> void:
	box(p + Vector3(0, 2.6, 0), Vector3(0.14, 5.2, 0.14), mat("concrete", 1.0), true)
	var dx := -signf(p.x) * 0.5
	box(p + Vector3(dx, 5.15, 0), Vector3(1.1, 0.08, 0.08), mat("metal"))
	box(p + Vector3(dx * 2, 5.08, 0), Vector3(0.35, 0.14, 0.25), flat(Color(1.0, 0.7, 0.35), 1, 3.0))
	omni(p + Vector3(dx * 2, 4.8, 0), Color(1.0, 0.68, 0.35), 2.2, 11)

func fir(p: Vector3, garland: bool) -> void:
	box(p + Vector3(0, 0.5, 0), Vector3(0.3, 1.0, 0.3), mat("wood"), true)
	for i in 5:
		var c := CylinderMesh.new()
		c.top_radius = 0.02
		c.bottom_radius = 1.7 - i * 0.27
		c.height = 1.3
		c.radial_segments = 11
		mesh(c, p + Vector3(0, 1.3 + i * 0.62, 0), mat("fabric", 1.5, Color(0.09, 0.22, 0.14)), null, Vector3(0, i * 0.4, 0))
		var s := CylinderMesh.new()
		s.top_radius = 0.02
		s.bottom_radius = (1.7 - i * 0.27) * 0.6
		s.height = 0.75
		s.radial_segments = 11
		mesh(s, p + Vector3(0, 1.62 + i * 0.62, 0), mat("snow", 0.6))
		if garland:
			for k in 10:
				var a := k * TAU / 10 + i
				var rr := (1.7 - i * 0.27) * 0.78
				box(p + Vector3(cos(a) * rr, 1.0 + i * 0.62, sin(a) * rr), Vector3.ONE * 0.09, flat([Color.RED, Color.GOLD, Color.CYAN, Color.MAGENTA][(k + i) % 4], 1, 3.0))
	if garland:
		omni(p + Vector3(0, 2.5, 1.5), Color(1, 0.55, 0.4), 1.5, 8)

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
			box(p + Vector3(-1.37, 1.15 + j * 0.45, -1.0 + i * 0.33), Vector3(0.08, 0.3, 0.13), flat(Color.from_hsv(randf(), 0.7, 0.7), 0.2))
	box(p + Vector3(-1.4, 0.92, 0), Vector3(0.25, 0.07, 2.6), mat("metal"))
	label("КИОСК «ОКЕАН»\nкруглосуточно", p + Vector3(-1.34, 2.35, 0), 52, Color(1, 0.9, 0.3), null, -PI / 2)
	omni(p + Vector3(-2, 1.9, 0), Color(1, 0.8, 0.5), 2.0, 7)

func bus_stop(p: Vector3) -> void:
	box(p + Vector3(-0.8, 1.2, 0), Vector3(0.1, 2.4, 4), mat("concrete", 0.6, Color(0.7, 0.85, 1)), true)
	box(p + Vector3(0, 2.45, 0), Vector3(1.9, 0.12, 4.2), mat("metal"))
	label("ост. «Бухта Тихая»\nавт. 31, 49", p + Vector3(-0.72, 1.6, 0), 40, Color(0.1, 0.1, 0.15), null, PI / 2)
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

func school() -> void:
	var c := Vector3(0, 0, -171)
	var br := mat("brick", 0.4, Color(0.75, 0.7, 0.68))
	box(c + Vector3(0, 5, 0), Vector3(34, 10, 10), br, true)
	box(c + Vector3(-14, 6.5, 1), Vector3(7, 13, 9), br, true)
	box(c + Vector3(0, 10.2, 0), Vector3(35, 0.4, 11), mat("snow", 0.3))
	box(c + Vector3(-14, 13.2, 1), Vector3(7.6, 0.4, 9.6), mat("snow", 0.3))
	for f in 3:
		for i in 11:
			var x := -9.5 + i * 2.6
			box(c + Vector3(x, 2.0 + f * 3.0, 5.03), Vector3(1.5, 1.9, 0.06), mat("concrete", 1.0))
			box(c + Vector3(x, 2.0 + f * 3.0, 5.07), Vector3(1.25, 1.65, 0.04), flat(Color(0.015, 0.018, 0.025), 0.2))
			if (i + f) % 3 == 0:
				for k in 2:
					var bd := box(c + Vector3(x, 1.7 + f * 3.0 + k * 0.6, 5.12), Vector3(1.6, 0.18, 0.05), mat("wood", 1.5))
					bd.rotation.z = randf_range(-0.35, 0.35)
	box(c + Vector3(-1, 1.4, 5.1), Vector3(2.4, 2.8, 0.12), mat("wood", 0.8, Color(0.5, 0.4, 0.35)))
	for k in 5:
		box(c + Vector3(-1, 0.5 + k * 0.5, 5.22), Vector3(2.3, 0.07, 0.05), mat("metal"))
	label("ШКОЛА-ИНТЕРНАТ № 7", c + Vector3(-1, 3.45, 5.2), 90, Color(0.75, 0.7, 0.6))
	# низкое окно, через которое лезут
	box(c + Vector3(11.5, 1.9, 5.12), Vector3(1.5, 1.4, 0.05), flat(Color(0.0, 0.0, 0.0), 1.0))
	window_board = box(c + Vector3(11.5, 1.25, 5.2), Vector3(1.7, 0.1, 0.25), mat("wood", 1.0))
	omni(c + Vector3(-1, 4.5, 7), Color(0.45, 0.55, 0.8), 0.7, 12)

func make_crate(p: Vector3) -> Node3D:
	var r := Node3D.new()
	r.position = p
	add_child(r)
	box(Vector3(0, 0.35, 0), Vector3(0.75, 0.7, 0.75), mat("wood", 1.4), false, r)
	for y in [0.04, 0.66]:
		box(Vector3(0, y, 0), Vector3(0.8, 0.08, 0.8), mat("wood", 2.0, Color(0.7, 0.6, 0.5)), false, r)
	return r
