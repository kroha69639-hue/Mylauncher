class_name Extras
extends RefCounted
## Всё, что нанесено на карту помимо домов и дорог: заборы, лестницы, магазины,
## остановки, мусорки, опоры ЛЭП, площадки, детсады, школы, храм, стройки.
var t: Town
var _roadh := {}     # клетка 40 м -> отрезки [a, b, полуширина]
var _edges := {}     # клетка 40 м -> стены домов [a, b, наружу]
var _groups := {}
var _signs: Array = []
var _glass: StandardMaterial3D

const KIND := {"convenience": "ПРОДУКТЫ", "supermarket": "СУПЕРМАРКЕТ", "pharmacy": "АПТЕКА", "hairdresser": "ПАРИКМАХЕРСКАЯ", "chemist": "ХОЗТОВАРЫ", "car_repair": "АВТОСЕРВИС",
	"cafe": "КАФЕ", "fast_food": "ЗАКУСОЧНАЯ", "restaurant": "РЕСТОРАН", "bar": "БАР", "bank": "БАНК", "post_office": "ПОЧТА", "clothes": "ОДЕЖДА", "mobile_phone": "СВЯЗЬ",
	"greengrocer": "ОВОЩИ", "florist": "ЦВЕТЫ", "garden_centre": "ВСЁ ДЛЯ САДА", "outpost": "ПУНКТ ВЫДАЧИ", "books": "КНИГИ", "toys": "ИГРУШКИ", "shoes": "ОБУВЬ",
	"jewelry": "ЮВЕЛИРНЫЙ", "hardware": "ПРОМТОВАРЫ", "doityourself": "СТРОЙМАТЕРИАЛЫ", "car_parts": "АВТОЗАПЧАСТИ", "copyshop": "КСЕРОКС", "pet": "ЗООТОВАРЫ",
	"computer": "КОМПЬЮТЕРЫ", "electronics": "ЭЛЕКТРОНИКА", "clinic": "КЛИНИКА", "dentist": "СТОМАТОЛОГИЯ", "doctors": "ВРАЧ", "beauty": "САЛОН КРАСОТЫ", "alcohol": "НАПИТКИ", "tyres": "ШИНЫ"}

func _init(town: Town) -> void:
	t = town
	for r in t.data.roads:
		for i in range(1, r.p.size()):
			var a := _v2(r.p[i - 1])
			var b := _v2(r.p[i])
			_hash(_roadh, a, b, [a, b, float(r.w) / 2, float(r.w)])
	for bl in t.data.buildings:
		var poly := t._poly(bl)
		var area := 0.0
		for i in poly.size():
			area += poly[i - 1].cross(poly[i])
		for i in poly.size():
			var a := poly[i - 1]
			var b := poly[i]
			if a.distance_to(b) > 1.0:
				var d := (b - a).normalized()
				_hash(_edges, a, b, [a, b, Vector2(d.y, -d.x) * (1.0 if area > 0 else -1.0)])

static func _v2(p: Array) -> Vector2:
	return Vector2(p[0], p[1])

func _hash(h: Dictionary, a: Vector2, b: Vector2, value: Array) -> void:
	var lo := a.min(b) - Vector2(6, 6)
	var hi := a.max(b) + Vector2(6, 6)
	for i in range(floori(lo.x / 40.0), floori(hi.x / 40.0) + 1):
		for j in range(floori(lo.y / 40.0), floori(hi.y / 40.0) + 1):
			var k := Vector2i(i, j)
			if not h.has(k):
				h[k] = []
			h[k].append(value)

## Ближайший отрезок: [расстояние, точка, отрезок]
func _near(h: Dictionary, p: Vector2, reach := 40.0) -> Array:
	var best: Array = []
	var k := Vector2i(floori(p.x / 40.0), floori(p.y / 40.0))
	for i in [-1, 0, 1]:
		for j in [-1, 0, 1]:
			for s in h.get(k + Vector2i(i, j), []):
				var q := Geometry2D.get_closest_point_to_segment(p, s[0], s[1])
				var d := q.distance_to(p)
				if d < reach:
					reach = d
					best = [d, q, s]
	return best

func _v3(p: Vector2, y := 0.0) -> Vector3:
	return Vector3(p.x, y, p.y)

func _dorm_zone(p: Vector2) -> bool:
	var l := (Vector3(p.x, 0, p.y) - Town.DORM).rotated(Vector3.UP, -Town.DORM_YAW)
	return l.x > -55.0 and l.x < 50.0 and l.z > -18.0 and l.z < 26.0

func _st(name: String, at: Vector2, material: Material) -> SurfaceTool:
	return t._tool(_groups, "%s,%d,%d" % [name, floori(at.x / 96.0), floori(at.y / 96.0)], material)

func _wall_quad(st: SurfaceTool, a: Vector2, b: Vector2, y0: float, y1: float, u := 1.0) -> void:
	var d := (b - a).normalized()
	t._quad(st, [_v3(a, y0), _v3(b, y0), _v3(b, y1), _v3(a, y1)], [Vector2(0, 1), Vector2(u, 1), Vector2(u, 0), Vector2.ZERO], Vector3(d.y, 0, -d.x))

func commit(range_end := 240.0) -> void:
	for key in _groups:
		var st: SurfaceTool = _groups[key][0]
		st.generate_tangents()
		var mi := t.mesh(st.commit(), Vector3.ZERO, _groups[key][1], t.still)
		mi.visibility_range_end = range_end
	_groups.clear()

# ── заборы и стены (до прокладки маршрута: они влияют на проходы)
func barriers() -> void:
	t.drape = true
	var bars := Town.decal_mat("fence", Color.WHITE, true)
	var concrete := _two(Town.mat("concrete", 0.5, Color(0.62, 0.6, 0.58)))
	var brick := _two(Town.mat("brick", 0.5, Color(0.8, 0.72, 0.68)))
	var snow := _two(Town.mat("snow", 0.5))
	var gates: Array = t.data.gates.map(func(g): return _v2(g))
	var faces := {}
	for bar in t.data.barriers:
		var kind: String = bar.k
		var h := 1.6 if kind == "fence" else (2.2 if kind == "wall" else 1.3)
		for i in range(1, bar.p.size()):
			var a := _v2(bar.p[i - 1])
			var b := _v2(bar.p[i])
			var n := ceili(a.distance_to(b) / 2.4)
			for k in n:
				var p := a.lerp(b, float(k) / n)
				var q := a.lerp(b, float(k + 1) / n)
				var m := (p + q) / 2
				if _dorm_zone(m) or m.distance_to(Vector2(Town.START.x, Town.START.z)) < 16.0:
					continue
				var road := _near(_roadh, m, 8.0)
				if not road.is_empty() and road[0] < road[2][2] + 1.4:
					continue
				if gates.any(func(g): return absf(g.x - m.x) < 2.6 and absf(g.y - m.y) < 2.6):
					continue
				if kind == "fence":
					_wall_quad(_st("fence", m, bars), p, q, 0.0, h)
				else:
					var mat_: Material = brick if kind == "wall" else concrete
					var s := (q - p).normalized().orthogonal() * 0.18
					_wall_quad(_st(kind, m, mat_), p + s, q + s, 0.0, h, 1.2)
					_wall_quad(_st(kind, m, mat_), q - s, p - s, 0.0, h, 1.2)
					t._quad(_st("cap", m, snow), [_v3(p - s, h), _v3(q - s, h), _v3(q + s, h), _v3(p + s, h)], [Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN], Vector3.UP)
				var key := Vector2i(floori(m.x / 64.0), floori(m.y / 64.0))
				if not faces.has(key):
					faces[key] = PackedVector3Array()
				var gp := t.height(p.x, p.y)
				var gq := t.height(q.x, q.y)
				faces[key].append_array(PackedVector3Array([_v3(p, gp), _v3(q, gq), _v3(q, gq + h), _v3(p, gp), _v3(q, gq + h), _v3(p, gp + h)]))
				for j in 4:
					var c := p.lerp(q, j / 3.0)
					var cell := Vector2i(roundi(c.x / t.cell), roundi(c.y / t.cell))
					if t.astar.region.has_point(cell):
						t.astar.set_point_solid(cell, true)
	for key in faces:
		var body := StaticBody3D.new()
		var cs := CollisionShape3D.new()
		var sh := ConcavePolygonShape3D.new()
		sh.backface_collision = true
		sh.set_faces(faces[key])
		cs.shape = sh
		body.add_child(cs)
		t.still.add_child(body)
	commit(220.0)
	t.drape = false

static func _two(m: StandardMaterial3D) -> StandardMaterial3D:
	var c: StandardMaterial3D = m.duplicate()
	c.cull_mode = BaseMaterial3D.CULL_DISABLED
	return c

# ── лестницы, откосы, переходы, провода
func ground_details() -> void:
	t.drape = true
	surfaces()
	var step := _two(Town.mat("concrete", 0.8, Color(0.55, 0.53, 0.52)))
	var rail := _two(Town.mat("metal", 1.0, Color(0.75, 0.6, 0.3)))
	var snow := _two(Town.mat("snow", 0.3, Color(0.9, 0.92, 1.0)))
	for r in t.data.roads:
		if r.k != "steps":
			continue
		for i in range(1, r.p.size()):
			var a := _v2(r.p[i - 1])
			var b := _v2(r.p[i])
			var len := a.distance_to(b)
			if len < 0.4:
				continue
			var d := (b - a) / len
			var s := d.orthogonal() * 0.95
			var x := 0.2
			while x < len:
				var p := a + d * x
				t._quad(_st("step", p, step), [_v3(p - s, 0.15), _v3(p + s, 0.15), _v3(p + s + d * 0.28, 0.15), _v3(p - s + d * 0.28, 0.15)], [Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN], Vector3.UP)
				_wall_quad(_st("step", p, step), p - s, p + s, 0.0, 0.15)
				x += 0.5
			for side in [-1.0, 1.0]:
				_wall_quad(_st("rail", a, rail), a + s * side, b + s * side, 0.88, 0.94)
				for k in int(len / 2.0) + 1:
					var p: Vector2 = a + d * (k * 2.0) + s * side
					_wall_quad(_st("rail", p, rail), p, p + d * 0.07, 0.0, 0.92)
	for line in t.data.banks:
		for i in range(1, line.size()):
			var a := _v2(line[i - 1])
			var b := _v2(line[i])
			if a.distance_to(b) < 0.3 or _dorm_zone((a + b) / 2):
				continue
			var s := (b - a).normalized().orthogonal() * 1.1
			for side in [-1.0, 1.0]:
				t._quad(_st("bank", a, snow), [_v3(a + s * side), _v3(b + s * side), _v3(b, 0.45), _v3(a, 0.45)], [Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN], Vector3.UP)
	var paint := _two(Town.flat(Color(0.75, 0.75, 0.7)))
	for c in t.data.crossings:
		var p := _v2(c)
		var road := _near(_roadh, p, 6.0)
		if road.is_empty():
			continue
		var d: Vector2 = (road[2][1] - road[2][0]).normalized()
		var s := d.orthogonal()
		var half: float = road[2][2]
		var x := -half + 0.3
		while x < half - 0.5:
			var o: Vector2 = road[1] + s * x
			t._quad(_st("zebra", p, paint), [_v3(o - d * 1.5, 0.14), _v3(o + d * 1.5, 0.14), _v3(o + d * 1.5 + s * 0.45, 0.14), _v3(o - d * 1.5 + s * 0.45, 0.14)], [Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN], Vector3.UP)
			x += 0.9
	commit(200.0)
	t.drape = false

## Асфальт парковок и спортплощадок, трубы теплотрассы, заброшенные рельсы.
func surfaces() -> void:
	var asphalt := _two(Town.mat("walk", 0.3, Color(0.5, 0.52, 0.6)))
	var court := _two(Town.mat("walk", 0.3, Color(0.75, 0.55, 0.5)))
	for a in t.data.areas:
		if not a.k in ["parking", "pitch"]:
			continue
		var poly := t._poly(a)
		var ids := Geometry2D.triangulate_polygon(poly)
		var st := _st(a.k, poly[0], asphalt if a.k == "parking" else court)
		for i in range(0, ids.size(), 3):
			_tri(st, poly[ids[i]], poly[ids[i + 1]], poly[ids[i + 2]], 0.04)
	var rust := _two(Town.mat("metal", 1.0, Color(0.55, 0.4, 0.32)))
	for line in t.data.oldrail:
		for i in range(1, line.size()):
			var a := _v2(line[i - 1])
			var b := _v2(line[i])
			var side := (b - a).normalized().orthogonal()
			for o in [-0.76, 0.76]:
				t._quad(_st("rust", a, rust), [_v3(a + side * (o - 0.06), 0.13), _v3(b + side * (o - 0.06), 0.13), _v3(b + side * (o + 0.06), 0.13), _v3(a + side * (o + 0.06), 0.13)], [Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN], Vector3.UP)
	var pipe := _two(Town.mat("metal", 0.6, Color(1.1, 1.15, 1.3)))
	for line in t.data.pipes:
		for i in range(1, line.size()):
			var a := _v2(line[i - 1])
			var b := _v2(line[i])
			var side := (b - a).normalized().orthogonal() * 0.35
			for y in [0.7, 1.15]:
				_wall_quad(_st("pipe", a, pipe), a + side, b + side, y, y + 0.4)
				_wall_quad(_st("pipe", a, pipe), a - side, b - side, y, y + 0.4)

## Треугольник, разбитый на мелкие, чтобы лечь по склону.
func _tri(st: SurfaceTool, a: Vector2, b: Vector2, c: Vector2, lift: float) -> void:
	var longest := maxf(a.distance_to(b), maxf(b.distance_to(c), c.distance_to(a)))
	if longest > 4.0:
		var ab := (a + b) / 2
		var bc := (b + c) / 2
		var ca := (c + a) / 2
		for tri in [[a, ab, ca], [ab, b, bc], [ca, bc, c], [ab, bc, ca]]:
			_tri(st, tri[0], tri[1], tri[2], lift)
		return
	for p in [a, b, c]:
		st.set_normal(Vector3.UP)
		st.set_uv(p * 0.3)
		st.add_vertex(Vector3(p.x, t.height(p.x, p.y) + lift, p.y))

# ── площадки
func playgrounds() -> void:
	var n := 0
	for a in t.data.areas:
		var poly := t._poly(a)
		var mid := t._mid(poly)
		if a.k == "playground" and t._is_free(mid, 1):
			n += 1
			t.group_at(mid)
			match n % 4:
				0: t.swing(mid)
				1:
					t.sandbox(mid)
					t.bench(mid + Vector3(2.4, 0, 0), PI / 2)
				2: slide(mid)
				3: carousel(mid)
			var red := Town.mat("metal", 1.5, Color(1.2, 0.5, 0.35))
			if t._is_free(mid + Vector3(3.5, 0, 2.5)):   # турник
				for x in [-0.6, 0.6]:
					t.box(mid + Vector3(3.5 + x, 0.9, 2.5), Vector3(0.07, 1.8, 0.07), red)
				t.box(mid + Vector3(3.5, 1.8, 2.5), Vector3(1.2, 0.06, 0.06), red)
			t.cur = null
		elif a.k == "pitch":
			t.drape = true
			var wood := _two(Town.mat("wood", 0.8, Color(0.8, 0.85, 1.0)))
			for i in poly.size():
				if poly[i - 1].distance_to(poly[i]) > 0.5 and t.off_route(_v3(poly[i])) > 3.0:
					_wall_quad(_st("board", poly[i], wood), poly[i - 1], poly[i], 0.0, 1.0)
			t.drape = false
	commit(200.0)

func slide(p: Vector3) -> void:
	var blue := Town.mat("metal", 1.0, Color(0.5, 0.8, 1.6))
	for x in [-0.4, 0.4]:
		for z in [-0.4, 0.4]:
			t.box(p + Vector3(x, 0.7, z), Vector3(0.08, 1.4, 0.08), blue, true)
	t.box(p + Vector3(0, 1.4, 0), Vector3(1.0, 0.08, 1.0), Town.mat("wood"))
	var s := t.box(p + Vector3(1.55, 0.75, 0), Vector3(2.4, 0.07, 0.7), Town.mat("metal", 0.5, Color(1.8, 1.8, 1.9)))
	s.rotation.z = -0.55
	for i in 5:
		t.box(p + Vector3(-0.55 - i * 0.12, 1.2 - i * 0.26, 0), Vector3(0.1, 0.04, 0.7), blue)

func carousel(p: Vector3) -> void:
	var red := Town.mat("metal", 1.5, Color(1.3, 0.55, 0.4))
	var cm := CylinderMesh.new()
	cm.top_radius = 1.3
	cm.bottom_radius = 1.3
	cm.height = 0.12
	t.mesh(cm, p + Vector3(0, 0.35, 0), Town.mat("wood", 0.8))
	t.box(p + Vector3(0, 0.75, 0), Vector3(0.12, 0.8, 0.12), red, true)
	for i in 4:
		var a := i * PI / 2
		t.box(p + Vector3(cos(a), 0, sin(a)) * 1.15 + Vector3(0, 0.75, 0), Vector3(0.06, 0.75, 0.06), red)

# ── объекты из точек карты
func _sign(text: String, at: Vector3, yaw: float, size: int, back: Color) -> void:
	var w := clampf(text.length() * size * 0.0029, 1.0, 6.0)
	var plate := t.box(at, Vector3(w, size * 0.009, 0.06), Town.flat(back, 0.5, 0.35))
	plate.rotation.y = yaw
	var l := t.label(text, at + Vector3(sin(yaw), 0, cos(yaw)) * 0.045, size, Color(1, 0.97, 0.9), null, yaw)
	l.visibility_range_end = 110.0
	if text.length() * size * 0.0029 > 6.0:
		l.width = 1150
		l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART

func _window_mat() -> StandardMaterial3D:
	if _glass == null:
		_glass = StandardMaterial3D.new()
		_glass.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
		_glass.albedo_texture = load("res://tex/shop.png")
		_glass.albedo_color = Color(0.92, 0.9, 0.86)
	return _glass

## Магазин на ближайшей стене. Возвращает точку перед дверью.
func shopfront(p: Vector2, title: String, color: Color) -> Vector3:
	var e := _near(_edges, p, 30.0)
	if e.is_empty():
		return Vector3(p.x, 0, p.y)
	var a: Vector2 = e[2][0]
	var b: Vector2 = e[2][1]
	var d := (b - a).normalized()
	var n2: Vector2 = e[2][2]
	var q: Vector2 = e[1]
	var margin := minf(1.6, a.distance_to(b) / 2)
	var along := clampf((q - a).dot(d), margin, a.distance_to(b) - margin)
	q = a + d * along
	var level := 0
	for s in _signs:
		if s.distance_to(q) < 3.4:
			level += 1
	_signs.append(q)
	if level > 3:
		return _v3(q + n2 * 2.0)
	var n := _v3(n2)
	var yaw := atan2(n.x, n.z)
	var at := _v3(q) + n * 0.09
	var out := q + n2 * 0.8
	t.group(t.height(out.x, out.y))
	if level == 0:
		var r := Node3D.new()
		r.position = at
		r.rotation.y = yaw
		t.cur.add_child(r)
		t.box(Vector3(-0.65, 1.15, 0), Vector3(0.9, 2.3, 0.07), Town.mat("metal", 0.7, Color(0.5, 0.4, 0.35)), false, r)
		t.quad(Vector3(0.6, 1.45, 0.02), Vector2(1.4, 1.3), _window_mat(), Vector3.ZERO, r)
		var awning := t.box(Vector3(0, 2.45, 0.35), Vector3(2.8, 0.08, 0.75), Town.flat(color, 0.6), false, r)
		awning.rotation.x = 0.25
		if t.off_route(at) < 30.0:
			t.omni(Vector3(0, 2.0, 1.0), Color(1, 0.8, 0.5), 1.4, 6, r)
	_sign(title, at + n * 0.03 + Vector3(0, 2.85 + level * 0.52, 0), yaw, 52, color)
	t.cur = null
	return _v3(q + n2 * 1.8)

func pois() -> void:
	var colors := [Color(0.5, 0.07, 0.07), Color(0.06, 0.2, 0.45), Color(0.06, 0.33, 0.2), Color(0.55, 0.3, 0.05), Color(0.3, 0.1, 0.35)]
	var i := 0
	for p in t.data.poi:
		i += 1
		var at := Vector2(p.x, p.z)
		var pos := _v3(at)
		if _dorm_zone(at):
			continue
		if p.k != "shop" and p.k != "stop":
			t.group_at(pos)
		match p.k:
			"shop":
				if p.s in ["erotic", "funeral_directors", "alcohol"]:
					continue
				var title: String = p.n if p.n != "" and not p.n.begins_with("Владивосток") else KIND.get(p.s, "МАГАЗИН")
				var green: bool = p.s == "pharmacy"
				shopfront(at, title, Color(0.05, 0.38, 0.18) if green else colors[i % colors.size()])
			"stop": stop(at, p.n if p.n != "" else "Остановка")
			"bench":
				if t._is_free(pos):
					t.bench(pos, _face_road(at))
			"waste_disposal": t.dumpster(pos)
			"waste_basket":
				t.box(pos + Vector3(0, 0.4, 0), Vector3(0.35, 0.6, 0.35), Town.mat("metal", 1.5, Color(0.5, 0.7, 0.5)))
			"post_box":
				t.box(pos + Vector3(0, 1.1, 0), Vector3(0.45, 0.6, 0.3), Town.flat(Color(0.08, 0.2, 0.55), 0.5), true)
				t.box(pos + Vector3(0, 0.4, 0), Vector3(0.08, 0.8, 0.08), Town.mat("metal"))
			"lamp": t.lamp(pos, t.off_route(pos) < 25.0)
			"block": t.box(pos + Vector3(0, 0.25, 0), Vector3(0.7, 0.5, 0.7), Town.mat("concrete", 1.0), true)
			"liftgate": liftgate(at)
			"tower": tower(pos)
			"memorial": memorial(pos, p.n if p.n != "" else "ПАМЯТНИК")
		t.cur = null

func _face_road(at: Vector2) -> float:
	var road := _near(_roadh, at, 30.0)
	if road.is_empty():
		return 0.0
	var d: Vector2 = (road[1] - at).normalized()
	return atan2(d.x, d.y)

## Павильон сбоку от проезжей части, открытой стороной к дороге.
func stop_place(at: Vector2) -> Array:
	var road := {}
	var best: Array = []
	var k := Vector2i(floori(at.x / 40.0), floori(at.y / 40.0))
	var dist := 40.0
	for i in [-1, 0, 1]:
		for j in [-1, 0, 1]:
			for s in _roadh.get(k + Vector2i(i, j), []):
				if s[3] < 6.0:
					continue
				var q := Geometry2D.get_closest_point_to_segment(at, s[0], s[1])
				if q.distance_to(at) < dist:
					dist = q.distance_to(at)
					best = [q, s]
	if best.is_empty():
		return [at, 0.0]
	var d: Vector2 = (best[1][1] - best[1][0]).normalized().orthogonal()
	if d.dot(at - best[0]) < 0:
		d = -d
	var pos: Vector2 = best[0] + d * (best[1][2] + 1.6)
	return [pos, atan2(d.y, -d.x)]

func stop(at: Vector2, title: String) -> void:
	var pl := stop_place(at)
	var r := Node3D.new()
	r.position = _v3(pl[0])
	r.rotation.y = pl[1]
	t.add_child(r)
	var frame := Town.mat("metal", 0.7, Color(0.7, 0.85, 1.1))
	t.box(Vector3(-0.8, 1.2, 0), Vector3(0.08, 2.4, 4), Town.mat("concrete", 0.6, Color(0.7, 0.85, 1)), true, r)
	for z in [-1.95, 1.95]:
		t.box(Vector3(0.7, 1.2, z), Vector3(0.08, 2.4, 0.08), frame, true, r)
		t.box(Vector3(-0.4, 1.3, z), Vector3(0.75, 1.9, 0.05), Town.flat(Color(0.5, 0.7, 0.85, 0.25), 0.1), false, r)
	t.box(Vector3(0, 2.45, 0), Vector3(1.9, 0.12, 4.2), frame, false, r)
	t.box(Vector3(0, 2.55, 0), Vector3(1.85, 0.08, 4.15), Town.mat("snow", 0.6), false, r)
	t.box(Vector3(-0.45, 0.5, 0), Vector3(0.45, 0.07, 3.0), Town.mat("wood"), false, r)
	var l := t.label("ост. «%s»" % title, Vector3(-0.75, 1.75, 0), 44, Color(0.08, 0.08, 0.12), r, PI / 2)
	l.visibility_range_end = 90.0
	t.box(Vector3(0.9, 1.3, 2.5), Vector3(0.07, 2.6, 0.07), Town.mat("metal"), false, r)
	t.box(Vector3(0.9, 2.65, 2.5), Vector3(0.06, 0.5, 0.5), Town.flat(Color(0.95, 0.8, 0.1), 0.5, 0.3), false, r)

func liftgate(at: Vector2) -> void:
	var yaw := _face_road(at)
	var pos := _v3(at)
	t.box(pos + Vector3(0, 0.5, 0), Vector3(0.25, 1.0, 0.25), Town.flat(Color(0.8, 0.7, 0.1), 0.6))
	var arm := Node3D.new()
	arm.position = pos + Vector3(0, 1.0, 0)
	arm.rotation.y = yaw
	t.add_child(arm)
	var lift := Node3D.new()
	lift.rotation.z = 1.25
	arm.add_child(lift)
	for i in 6:
		t.box(Vector3(0.25 + i * 0.5, 0, 0), Vector3(0.5, 0.09, 0.07), Town.flat(Color(0.75, 0.05, 0.05) if i % 2 else Color(0.85, 0.85, 0.85), 0.5), false, lift)

func tower(p: Vector3) -> void:
	var m := Town.mat("metal", 0.5, Color(0.7, 0.72, 0.8))
	var h := 28.0
	for x in [-1.0, 1.0]:
		for z in [-1.0, 1.0]:
			var a := p + Vector3(x * 3.0, 0, z * 3.0)
			var b := p + Vector3(x * 0.8, h, z * 0.8)
			beam(a, b, 0.16, m)
	var prev := 3.0
	var y := 0.0
	while y < h - 4.0:
		var next := lerpf(3.0, 0.8, (y + 4.5) / h)
		for s in 4:
			var r := Basis(Vector3.UP, s * PI / 2)
			beam(p + r * Vector3(-prev, y, prev), p + r * Vector3(next, y + 4.5, next), 0.07, m)
			beam(p + r * Vector3(next, y + 4.5, next), p + r * Vector3(-next, y + 4.5, next), 0.07, m)
		prev = next
		y += 4.5
	for lv in [h - 0.3, h - 3.5]:
		t.box(p + Vector3(0, lv, 0), Vector3(7.0, 0.14, 0.14), m)
	var n := Node3D.new()
	n.position = p
	t.add_child(n)
	t.collide(n, Vector3(5, 3, 5), Vector3(0, 1.5, 0))

func beam(a: Vector3, b: Vector3, w: float, m: Material) -> void:
	var mi := t.box((a + b) / 2, Vector3(w, w, a.distance_to(b)), m)
	mi.basis = Basis.looking_at((b - a).normalized(), Vector3.UP if absf((b - a).normalized().y) < 0.99 else Vector3.RIGHT)

func wires() -> void:
	var m := Town.flat(Color(0.03, 0.03, 0.04))
	t.group(0.0)
	for line in t.data.power:
		for i in range(1, line.size()):
			var a := t.on_ground(Vector3(line[i - 1][0], 0, line[i - 1][1]), 27.5)
			var b := t.on_ground(Vector3(line[i][0], 0, line[i][1]), 27.5)
			var side := (b - a).normalized().cross(Vector3.UP)
			for o in [-3.0, 3.0]:
				beam(a + side * o, b + side * o, 0.06, m)
	t.cur = null

func memorial(p: Vector3, title: String) -> void:
	var stone := Town.mat("concrete", 0.6, Color(0.8, 0.78, 0.75))
	t.box(p + Vector3(0, 0.25, 0), Vector3(4, 0.5, 4), stone, true)
	t.box(p + Vector3(0, 0.7, 0), Vector3(2.4, 0.4, 2.4), stone)
	t.box(p + Vector3(0, 3.2, 0), Vector3(0.9, 4.6, 0.9), stone, true)
	t.box(p + Vector3(0, 5.75, 0), Vector3(0.5, 0.5, 0.5), Town.flat(Color(0.8, 0.1, 0.08), 0.4, 1.2))
	var yaw := _face_road(Vector2(p.x, p.z))
	var n := Vector3(sin(yaw), 0, cos(yaw))
	var l := t.label(title, p + Vector3(0, 2.2, 0) + n * 0.47, 26, Color(0.1, 0.08, 0.06), null, yaw)
	l.width = 170
	l.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART

# ── подъезды там, где они отмечены на карте
func entrances() -> void:
	var metal := _two(Town.mat("metal", 0.7, Color(0.55, 0.42, 0.35)))
	var slab := _two(Town.mat("concrete", 0.6))
	var lamp_mat := Town.flat(Color(1.0, 0.8, 0.45), 1.0, 2.5)
	for e in t.data.entrances:
		var at := _v2(e)
		if _dorm_zone(at):
			continue
		var w := _near(_edges, at, 3.0)
		if w.is_empty():
			continue
		var n2: Vector2 = w[2][2]
		var q: Vector2 = w[1] + n2 * 0.06
		var out := q + n2 * 0.8
		t.group(t.height(out.x, out.y))
		var r := Node3D.new()
		r.position = _v3(q)
		r.rotation.y = atan2(n2.x, n2.y)
		t.cur.add_child(r)
		t.box(Vector3(0, 1.1, 0.04), Vector3(1.4, 2.2, 0.1), metal, false, r)
		t.box(Vector3(0, 2.45, 0.6), Vector3(2.2, 0.14, 1.3), slab, false, r)
		t.box(Vector3(0, 2.57, 0.6), Vector3(2.15, 0.1, 1.25), Town.mat("snow", 0.8), false, r)
		t.box(Vector3(0, 0.06, 0.7), Vector3(2.0, 0.12, 1.4), slab, false, r)
		t.box(Vector3(0, 2.32, 0.14), Vector3(0.24, 0.1, 0.1), lamp_mat, false, r)
		if t.off_route(r.position) < 30.0:
			t.omni(Vector3(0, 2.2, 0.8), Color(1, 0.75, 0.4), 1.2, 6, r)
		t.cur = null

# ── особые здания
func specials() -> void:
	var done := {}
	var door := Town.mat("metal", 0.6, Color(0.7, 0.45, 0.35))
	var door2 := Town.mat("metal", 0.6, Color(0.5, 0.65, 0.8))
	var gi := 0
	for b in t.data.buildings:
		var poly := t._poly(b)
		var mid := t._mid(poly)
		var s: String = b.get("s", "")
		var h := t._height(b)
		var at := Vector2(mid.x, mid.z)
		if b.k == "garage" and s == "":
			var best: Array = []
			var score := 1e9
			for i in poly.size():
				var a := poly[i - 1]
				var c := poly[i]
				if a.distance_to(c) < 2.5:
					continue
				var road := _near(_roadh, (a + c) / 2, 30.0)
				if not road.is_empty() and road[0] < score:
					score = road[0]
					best = [a, c]
			if best.is_empty():
				continue
			var a: Vector2 = best[0]
			var c: Vector2 = best[1]
			var e := _near(_edges, (a + c) / 2, 1.0)
			if e.is_empty():
				continue
			var n2: Vector2 = e[2][2]
			t.drape = true
			var count := maxi(1, int(a.distance_to(c) / 3.4))
			var d := (c - a).normalized()
			for i in count:
				gi += 1
				var m := a.lerp(c, (i + 0.5) / count) + n2 * 0.05
				var w := minf(1.25, a.distance_to(c) / count / 2 - 0.15)
				_wall_quad(_st("gd%d" % (gi % 2), m, _two(door if gi % 2 else door2)), m - d * w, m + d * w, 0.0, 2.15)
				_wall_quad(_st("gl", m, _two(Town.flat(Color(0.04, 0.04, 0.04)))), m + n2 * 0.01, m + n2 * 0.01 + d * 0.06, 0.0, 2.15)
			t.drape = false
			continue
		if s == "tp":
			var e := _near(_edges, at, 30.0)
			if not e.is_empty():
				var q: Vector2 = e[1] + e[2][2] * 0.07
				var d: Vector2 = (e[2][1] - e[2][0]).normalized()
				t.drape = true
				_wall_quad(_st("tpd", q, _two(door)), q - d * 0.6, q + d * 0.6, 0.0, 2.1)
				_wall_quad(_st("tpw", q, _two(Town.flat(Color(0.95, 0.75, 0.05), 0.6, 0.2))), q - d * 0.22 + e[2][2] * 0.02, q + d * 0.22 + e[2][2] * 0.02, 1.35, 1.75)
				t.drape = false
		elif s == "church":
			t.group(b.y)
			church(mid, h)
			t.cur = null
		elif s == "kiosk":
			var k := _near(_edges, at, 12.0)
			if not k.is_empty():
				shopfront(at, "КИОСК", Color(0.06, 0.25, 0.5))
		elif s == "site":
			t.group(b.y)
			site(b, poly, mid, done.size() % 3 == 0)
			t.cur = null
			done["site%d" % done.size()] = true
		var title: String = b.get("n", "")
		if title == "":
			title = {"kinder": "ДЕТСКИЙ САД", "school": "ШКОЛА", "hospital": "ПОЛИКЛИНИКА"}.get(s, "")
		if title == "" or done.has(title) or _dorm_zone(at) or s == "tp":
			continue
		done[title] = true
		var pick: Array = []
		var score := -1e9
		for i in poly.size():
			var a := poly[i - 1]
			var c := poly[i]
			var len := a.distance_to(c)
			if len < 4.0:
				continue
			var road := _near(_roadh, (a + c) / 2, 40.0)
			var v: float = minf(len, 20.0) - (road[0] if not road.is_empty() else 40.0)
			if v > score:
				score = v
				pick = [a, c]
		if pick.is_empty():
			continue
		var m: Vector2 = (pick[0] + pick[1]) / 2
		var e := _near(_edges, m, 1.0)
		if e.is_empty():
			continue
		var n := _v3(e[2][2])
		t.group(maxf(t.height(m.x + n.x, m.y + n.z), float(b.y) - 1.0))
		_sign(title, _v3(m, minf(h - 0.4, 3.4)) + n * 0.15, atan2(n.x, n.z), 72, Color(0.08, 0.14, 0.35))
		t.cur = null

func church(p: Vector3, h: float) -> void:
	var white := Town.flat(Color(0.86, 0.85, 0.82), 0.7)
	var gold := Town.flat(Color(1.0, 0.72, 0.2), 0.25, 0.35, 0.9)
	for dome in [[Vector3.ZERO, 1.0], [Vector3(3.6, -1.6, 3.6), 0.5], [Vector3(-3.6, -1.6, -3.6), 0.5]]:
		var k: float = dome[1]
		var base: Vector3 = p + Vector3(dome[0].x, h + dome[0].y, dome[0].z)
		var drum := CylinderMesh.new()
		drum.top_radius = 1.7 * k
		drum.bottom_radius = 1.7 * k
		drum.height = 3.2 * k + 1.0
		t.mesh(drum, base + Vector3(0, drum.height / 2, 0), white)
		var onion := SphereMesh.new()
		onion.radius = 2.3 * k
		onion.height = 4.2 * k
		t.mesh(onion, base + Vector3(0, drum.height + 1.7 * k, 0), gold)
		var tip := CylinderMesh.new()
		tip.top_radius = 0.02
		tip.bottom_radius = 1.2 * k
		tip.height = 2.0 * k
		t.mesh(tip, base + Vector3(0, drum.height + 4.4 * k, 0), gold)
		var top := base + Vector3(0, drum.height + 6.0 * k, 0)
		t.box(top, Vector3(0.12, 1.6 * k, 0.12), gold)
		t.box(top + Vector3(0, 0.3 * k, 0), Vector3(0.9 * k, 0.12, 0.12), gold)
	t.omni(p + Vector3(0, h + 2.0, 6), Color(1, 0.75, 0.4), 2.0, 16)

func site(b: Dictionary, poly: PackedVector2Array, mid: Vector3, crane: bool) -> void:
	var h := t._height(b)
	var m := Town.mat("concrete", 0.4, Color(0.6, 0.58, 0.56))
	for i in poly.size():
		var a := poly[i - 1]
		var c := poly[i]
		var len := a.distance_to(c)
		var d := (c - a) / maxf(len, 0.01)
		for k in int(len / 4.0) + 1:
			var q := a + d * (k * 4.0)
			t.box(_v3(q, h / 2), Vector3(0.45, h, 0.45), m)
		for f in int(b.f) + 1:
			var slab := t.box(_v3((a + c) / 2, 0.15 + f * 2.8), Vector3(0.5, 0.3, len), m)
			slab.rotation.y = atan2(d.x, d.y)
	if crane:
		var yellow := Town.mat("metal", 0.5, Color(1.9, 1.35, 0.2))
		var base := _v3(poly[0]) + Vector3(-2.5, 0, -2.5)
		var top := h + 14.0
		for x in [-0.6, 0.6]:
			for z in [-0.6, 0.6]:
				t.box(base + Vector3(x, top / 2, z), Vector3(0.14, top, 0.14), yellow)
		var y := 1.0
		while y < top - 2.0:
			beam(base + Vector3(-0.6, y, 0.6), base + Vector3(0.6, y + 2.0, 0.6), 0.07, yellow)
			beam(base + Vector3(0.6, y, -0.6), base + Vector3(-0.6, y + 2.0, -0.6), 0.07, yellow)
			y += 2.0
		var dir := (mid - base).normalized()
		beam(base + Vector3(0, top, 0) - dir * 7.0, base + Vector3(0, top, 0) + dir * 24.0, 0.5, yellow)
		t.box(base + Vector3(0, top, 0) - dir * 6.0, Vector3(1.6, 1.2, 1.6), m)
		t.box(base + Vector3(0, top + 2.0, 0), Vector3(0.3, 0.3, 0.3), Town.flat(Color(1, 0.1, 0.05), 1.0, 5.0))
		beam(base + Vector3(0, top, 0) + dir * 18.0, base + Vector3(0, top - 9.0, 0) + dir * 18.0, 0.04, Town.flat(Color(0.05, 0.05, 0.05)))
