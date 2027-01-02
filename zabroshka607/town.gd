class_name Town
extends World
## Владивосток, район бухты Тихой, 1 января 2027 года.
## Улицы и дома — из OpenStreetMap (© участники OpenStreetMap, ODbL).
const START := Vector3(-408, 0, -316)          # двор, откуда выходят
const DORM := Vector3(-3.5, 0, 0.75)           # Борисенко, 102а
const DORM_YAW := -1.920                       # фасадом на запад, к улице Борисенко
const VIEW := 420.0
var mapped: Array = []     # подъезды, отмеченные на карте
const HX := -848.0      # сетка высот (SRTM)
const HZ := -772.0
const HC := 4.0
const HNX := 465
const HNZ := 401
var drape := false       # _quad кладёт геометрию на рельеф
static var _h := PackedFloat32Array()
var window_board: Node3D
var dorm: Node3D
var spots := {}
var route: Array = []
var data: Dictionary
var still: Node3D          # готовые крупные куски, bake их не трогает
var _named := {}           # клетка 20 м -> отрезки улиц с названием
static var _twosided := {}
static var _proto := {}

func dw(local: Vector3) -> Vector3:      # из координат общежития в мировые
	return DORM + local.rotated(Vector3.UP, DORM_YAW)

static func _load_heights() -> void:
	if _h.size():
		return
	var raw := FileAccess.get_file_as_bytes("res://heights.bin")
	_h.resize(HNX * HNZ)
	for i in HNX * HNZ:
		_h[i] = raw.decode_s16(i * 2) / 100.0

## Высота земли — ровно та же, что у треугольников грунта.
func height(x: float, z: float) -> float:
	var u := clampf((x - HX) / HC, 0.0, HNX - 1.001)
	var v := clampf((z - HZ) / HC, 0.0, HNZ - 1.001)
	var i := int(u)
	var j := int(v)
	var fx := u - i
	var fz := v - j
	var k := j * HNX + i
	var a := _h[k]
	var d := _h[k + HNX + 1]
	if fx >= fz:
		return a + (_h[k + 1] - a) * fx + (d - _h[k + 1]) * fz
	return a + (_h[k + HNX] - a) * fz + (d - _h[k + HNX]) * fx

func on_ground(p: Vector3, up := 0.0) -> Vector3:
	return Vector3(p.x, height(p.x, p.z) + up, p.z)

## Всё, что ставится дальше через box/label/omni, поднимается на y одним куском.
func group(y: float) -> Node3D:
	var g := Node3D.new()
	g.set_meta("y", y)
	add_child(g)
	cur = g
	return g

func group_at(p: Vector3) -> Node3D:
	return group(height(p.x, p.z))

func _settle() -> void:
	for c in get_children():
		if c == still or not c is Node3D:
			continue
		if c.has_meta("y"):
			c.position.y += float(c.get_meta("y"))
		elif c is MultiMeshInstance3D and c.position == Vector3.ZERO:
			var mm: MultiMesh = c.multimesh
			for i in mm.instance_count:
				var x := mm.get_instance_transform(i)
				x.origin.y += height(x.origin.x, x.origin.z)
				mm.set_instance_transform(i, x)
		else:
			c.position.y += height(c.position.x, c.position.z)
	for k in spots:
		spots[k].y += height(spots[k].x, spots[k].z)

func v3(a: Array, y := 0.0) -> Vector3:
	return Vector3(a[0], y, a[1])

func build(morning := false) -> void:
	seed(2027)
	data = JSON.parse_string(FileAccess.get_file_as_string("res://city.json"))
	_load_heights()
	setup_grid(-420, -378, 900, 780, 2.0)
	still = Node3D.new()
	add_child(still)
	_ground()
	_sea()
	mapped = data.entrances.map(func(e): return Vector2(e[0], e[1]))
	_buildings_block()
	_fence_and_dorm()
	spots["gate"] = dw(Vector3(9, 0, 25))
	var extras := Extras.new(self)
	extras.barriers()
	_plan_spots(extras)
	_buildings_mesh()
	drape = true
	_roads()
	drape = false
	_trams()
	_lamps_and_signs()
	_trees()
	extras.playgrounds()
	extras.entrances()
	extras.pois()
	extras.specials()
	extras.ground_details()
	extras.wires()
	_cars()
	_start_yard()
	_route_props()
	chimneys()
	_settle()
	# границы карты
	wall(Vector3(-842, 100, 20), Vector3(2, 400, 1600))
	wall(Vector3(950, 100, 20), Vector3(2, 400, 1600))
	wall(Vector3(55, 100, -765), Vector3(1800, 400, 2))
	wall(Vector3(55, 100, 805), Vector3(1800, 400, 2))
	randomize()

func finish() -> void:
	bake([window_board, still], 48.0)
	for mi in find_children("*", "GeometryInstance3D", true, false):
		if mi.get_aabb().size.length() < 200.0 and mi.global_position.length() < 500.0:
			mi.visibility_range_end = VIEW

# ── расстояния
func off_route(p: Vector3) -> float:
	var best := 1e9
	for i in range(0, route.size(), 3):
		best = minf(best, Vector2(route[i].x - p.x, route[i].z - p.z).length())
	return best

func on_route(f: float) -> Vector3:
	return route[clampi(int(f * (route.size() - 1)), 0, route.size() - 1)]

func beside(f: float, dist: float) -> Vector3:
	var i := clampi(int(f * (route.size() - 1)), 2, route.size() - 3)
	var d: Vector3 = (route[i + 2] - route[i - 2]).normalized()
	var s := Vector3(-d.z, 0, d.x)
	for m in [dist, -dist, dist + 2.0, -dist - 2.0, dist + 4.0, -dist - 4.0]:
		var p: Vector3 = route[i] + s * m
		if _is_free(p, 1):
			return p
	return route[i] + s * dist

func _is_free(p: Vector3, r := 0) -> bool:
	for i in range(-r, r + 1):
		for j in range(-r, r + 1):
			var c := Vector2i(roundi(p.x / cell) + i, roundi(p.z / cell) + j)
			if not astar.region.has_point(c) or astar.is_point_solid(c):
				return false
	return true

func street_at(p: Vector3) -> String:
	var best := 35.0
	var name := ""
	var k := Vector2i(floori(p.x / 40.0), floori(p.z / 40.0))
	var at := Vector2(p.x, p.z)
	for i in [-1, 0, 1]:
		for j in [-1, 0, 1]:
			for s in _named.get(k + Vector2i(i, j), []):
				var d := Geometry2D.get_closest_point_to_segment(at, s[0], s[1]).distance_to(at)
				if d < best:
					best = d
					name = s[2]
	return name

# ── земля и море
func _ground() -> void:
	var snow: StandardMaterial3D = mat("snow", 0.2).duplicate()
	snow.cull_mode = BaseMaterial3D.CULL_DISABLED
	var n := 16
	for tz in 25:
		for tx in 29:
			var verts := PackedVector3Array()
			var norms := PackedVector3Array()
			var idx := PackedInt32Array()
			for j in n + 1:
				for i in n + 1:
					var x := HX + (tx * n + i) * HC
					var z := HZ + (tz * n + j) * HC
					verts.append(Vector3(x, height(x, z), z))
					norms.append(Vector3(height(x - HC, z) - height(x + HC, z), 2.0 * HC, height(x, z - HC) - height(x, z + HC)).normalized())
			for j in n:
				for i in n:
					var k := j * (n + 1) + i
					idx.append_array(PackedInt32Array([k, k + 1, k + n + 2, k, k + n + 2, k + n + 1]))
			var arr := []
			arr.resize(Mesh.ARRAY_MAX)
			arr[Mesh.ARRAY_VERTEX] = verts
			arr[Mesh.ARRAY_NORMAL] = norms
			arr[Mesh.ARRAY_INDEX] = idx
			var am := ArrayMesh.new()
			am.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, arr)
			mesh(am, Vector3.ZERO, snow, still).visibility_range_end = VIEW + 60.0
			var faces := PackedVector3Array()
			for i in idx:
				faces.append(verts[i])
			_solid(faces)

func _solid(faces: PackedVector3Array) -> void:
	var body := StaticBody3D.new()
	var cs := CollisionShape3D.new()
	var sh := ConcavePolygonShape3D.new()
	sh.backface_collision = true
	sh.set_faces(faces)
	cs.shape = sh
	body.add_child(cs)
	still.add_child(body)

func _sea() -> void:
	var pts := PackedVector2Array()
	for p in data.coast:
		pts.append(Vector2(p[0], p[1]))
	pts.append(Vector2(2100, 1200))
	pts.append(Vector2(470, 1200))
	var tris := Geometry2D.triangulate_polygon(pts)
	var st := SurfaceTool.new()
	st.begin(Mesh.PRIMITIVE_TRIANGLES)
	for i in tris:
		st.set_normal(Vector3.UP)
		st.add_vertex(Vector3(pts[i].x, 0.06, pts[i].y))
	if tris.size():
		var m := flat(Color(0.03, 0.07, 0.12), 0.08, 0.0, 0.7).duplicate() as StandardMaterial3D
		m.cull_mode = BaseMaterial3D.CULL_DISABLED
		mesh(st.commit(), Vector3.ZERO, m, still)

# ── дома
func _poly(b: Dictionary) -> PackedVector2Array:
	var p := PackedVector2Array()
	for q in b.p:
		p.append(Vector2(q[0], q[1]))
	return p

func block_poly(poly: PackedVector2Array, pad := 0.6) -> void:
	var lo := poly[0]
	var hi := poly[0]
	for p in poly:
		lo = lo.min(p)
		hi = hi.max(p)
	for i in range(floori((lo.x - pad) / cell), ceili((hi.x + pad) / cell) + 1):
		for j in range(floori((lo.y - pad) / cell), ceili((hi.y + pad) / cell) + 1):
			var c := Vector2i(i, j)
			if not astar.region.has_point(c):
				continue
			var at := Vector2(i, j) * cell
			var solid := Geometry2D.is_point_in_polygon(at, poly)
			for k in poly.size():
				if solid:
					break
				solid = Geometry2D.get_closest_point_to_segment(at, poly[k - 1], poly[k]).distance_to(at) < pad
			if solid:
				astar.set_point_solid(c, true)

func _buildings_block() -> void:
	var faces := {}
	for b in data.buildings:
		var poly := _poly(b)
		block_poly(poly)
		var lo := 1e9
		var hi := -1e9
		for i in poly.size():
			for k in 4:
				var q := poly[i - 1].lerp(poly[i], k / 4.0)
				var y := height(q.x, q.y)
				lo = minf(lo, y)
				hi = maxf(hi, y)
		lo = maxf(lo, 0.0)
		b["lo"] = lo - 0.4
		b["y"] = hi if b.k == "garage" else maxf(lerpf(lo, hi, 0.5), 0.0)
		var h: float = _height(b) + float(b.y)
		var key := Vector2i(floori(poly[0].x / 64.0), floori(poly[0].y / 64.0))
		if not faces.has(key):
			faces[key] = PackedVector3Array()
		for i in poly.size():
			var a := Vector3(poly[i - 1].x, b.lo, poly[i - 1].y)
			var c := Vector3(poly[i].x, b.lo, poly[i].y)
			var up := Vector3(0, h - float(b.lo), 0)
			faces[key].append_array(PackedVector3Array([a, c, c + up, a, c + up, a + up]))
	for key in faces:
		var body := StaticBody3D.new()
		var cs := CollisionShape3D.new()
		var sh := ConcavePolygonShape3D.new()
		sh.backface_collision = true
		sh.set_faces(faces[key])
		cs.shape = sh
		body.add_child(cs)
		still.add_child(body)

func _height(b: Dictionary) -> float:
	if b.k == "garage":
		return 2.6
	return float(b.f) * 2.8 + 0.6

func _facade(name: String) -> StandardMaterial3D:
	var key := "facade|" + name
	if not _mats.has(key):
		var m := StandardMaterial3D.new()
		m.albedo_texture = load("res://tex/%s.png" % name)
		m.normal_enabled = true
		m.normal_texture = load("res://tex/%s_n.png" % name)
		m.emission_enabled = true
		m.emission = Color.BLACK
		m.emission_texture = load("res://tex/%s_e.png" % name)
		m.emission_energy_multiplier = 1.3
		m.cull_mode = BaseMaterial3D.CULL_DISABLED
		m.roughness = 0.92
		m.texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS_ANISOTROPIC
		_mats[key] = m
	return _mats[key]

func _tinted(name: String, tint: Color) -> StandardMaterial3D:
	var key := "tint|%s|%s" % [name, tint]
	if not _mats.has(key):
		var m: StandardMaterial3D = _facade(name).duplicate()
		m.albedo_color = tint
		_mats[key] = m
	return _mats[key]

func _canopy(groups: Dictionary, k: String, poly: PackedVector2Array, base: float, roof: Material) -> void:
	var rt := _tool(groups, k + "roof", roof)
	for i in Geometry2D.triangulate_polygon(poly):
		rt.set_normal(Vector3.UP)
		rt.set_uv(poly[i] * 0.1)
		rt.add_vertex(Vector3(poly[i].x, base + 3.0, poly[i].y))
	group(0.0)
	for p in poly:
		var y := height(p.x, p.y)
		box(Vector3(p.x, (y + base + 3.0) / 2, p.y), Vector3(0.14, maxf(0.2, base + 3.0 - y), 0.14), mat("metal"))
	cur = null

const COLOURS := {"white": Color(1, 1, 1), "blue": Color(0.55, 0.75, 1.15), "pink": Color(1.2, 0.72, 0.78), "grey": Color(0.75, 0.75, 0.78), "gray": Color(0.75, 0.75, 0.78), "orange": Color(1.25, 0.72, 0.4), "yellow": Color(1.2, 1.05, 0.55), "brown": Color(0.75, 0.52, 0.4), "red": Color(1.1, 0.5, 0.45), "green": Color(0.65, 0.95, 0.65), "beige": Color(1.15, 1.02, 0.8)}

## Лифтовые будки, вентиляция и антенны на крышах.
func _rooftop(poly: PackedVector2Array, h: float, id: int) -> void:
	var best := 0.0
	var a := poly[0]
	var c := poly[1]
	for i in poly.size():
		if poly[i - 1].distance_to(poly[i]) > best:
			best = poly[i - 1].distance_to(poly[i])
			a = poly[i - 1]
			c = poly[i]
	var centre := Vector2.ZERO
	for p in poly:
		centre += p / poly.size()
	var d := (c - a).normalized()
	var count := clampi(int(best / 18.0), 1, 5)
	var g := group(0.0)
	for i in count:
		var q := centre + d * (i - (count - 1) / 2.0) * 16.0
		if not Geometry2D.is_point_in_polygon(q, poly):
			continue
		var hut := box(Vector3(q.x, h + 1.1, q.y), Vector3(2.6, 2.2, 3.2), mat("concrete", 0.5, Color(0.6, 0.58, 0.56)))
		hut.rotation.y = atan2(d.x, d.y)
		box(Vector3(q.x, h + 2.28, q.y), Vector3(2.7, 0.14, 2.7), mat("snow", 0.6))
		if (id + i) % 2:
			box(Vector3(q.x, h + 3.6, q.y), Vector3(0.06, 2.6, 0.06), mat("metal"))
			box(Vector3(q.x, h + 4.6, q.y), Vector3(0.9, 0.04, 0.04), mat("metal"))
	cur = null

## Двускатная или вальмовая крыша (там, где так отмечено на карте).
func _pitched_roof(groups: Dictionary, k: String, poly: PackedVector2Array, h: float, b: Dictionary) -> void:
	var best := 0.0
	var d := Vector2.RIGHT
	for i in poly.size():
		if poly[i - 1].distance_to(poly[i]) > best:
			best = poly[i - 1].distance_to(poly[i])
			d = (poly[i] - poly[i - 1]).normalized()
	var s := d.orthogonal()
	var lo := Vector2(1e9, 1e9)
	var hi := -lo
	for p in poly:
		var q := Vector2(p.dot(d), p.dot(s))
		lo = lo.min(q)
		hi = hi.max(q)
	var mid := (lo.y + hi.y) / 2
	var rise := minf((hi.y - lo.y) * 0.3, 3.5)
	var cut := 0.0 if b.r == "gabled" else minf((hi.x - lo.x) * 0.3, (hi.y - lo.y) / 2)
	var at := func(u: float, v: float, y: float) -> Vector3:
		var p := d * u + s * v
		return Vector3(p.x, y, p.y)
	var col: Color = COLOURS.get(String(b.get("rc", "")), Color(0.6, 0.62, 0.68))
	var st := _tool(groups, k + "pitch" + str(b.get("rc", "")), mat("metal", 0.4, col * 1.3))
	var r0: Vector3 = at.call(lo.x + cut, mid, h + rise)
	var r1: Vector3 = at.call(hi.x - cut, mid, h + rise)
	var c := [at.call(lo.x, lo.y, h), at.call(hi.x, lo.y, h), at.call(hi.x, hi.y, h), at.call(lo.x, hi.y, h)]
	var uv := [Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN]
	_quad(st, [c[0], c[1], r1, r0], uv, Vector3.UP)
	_quad(st, [c[2], c[3], r0, r1], uv, Vector3.UP)
	_quad(st, [c[1], c[2], r1, r1], uv, Vector3.UP)
	_quad(st, [c[3], c[0], r0, r0], uv, Vector3.UP)

func _tool(groups: Dictionary, key: String, material: Material) -> SurfaceTool:
	if not groups.has(key):
		var st := SurfaceTool.new()
		st.begin(Mesh.PRIMITIVE_TRIANGLES)
		groups[key] = [st, material]
	return groups[key][0]

func _commit(groups: Dictionary, tangents := true) -> void:
	for key in groups:
		var st: SurfaceTool = groups[key][0]
		if tangents:
			st.generate_tangents()
		var mi := mesh(st.commit(), Vector3.ZERO, groups[key][1], still)
		mi.visibility_range_end = VIEW + 60.0

func _quad(st: SurfaceTool, v: Array, uv: Array, n: Vector3) -> void:
	if drape:
		var flat_len := func(a: Vector3, b: Vector3) -> float: return Vector2(a.x - b.x, a.z - b.z).length()
		var nu := maxi(1, ceili(maxf(flat_len.call(v[0], v[1]), flat_len.call(v[3], v[2])) / 2.5))
		var nv := maxi(1, ceili(maxf(flat_len.call(v[0], v[3]), flat_len.call(v[1], v[2])) / 2.5))
		for i in nu:
			for j in nv:
				var ring := [Vector2(i, j), Vector2(i + 1, j), Vector2(i + 1, j + 1), Vector2(i, j + 1)]
				var pts: Array = []
				var tex: Array = []
				for r in ring:
					var fu: float = r.x / nu
					var fv: float = r.y / nv
					var p: Vector3 = (v[0] as Vector3).lerp(v[1], fu).lerp((v[3] as Vector3).lerp(v[2], fu), fv)
					p.y += height(p.x, p.z)
					pts.append(p)
					tex.append((uv[0] as Vector2).lerp(uv[1], fu).lerp((uv[3] as Vector2).lerp(uv[2], fu), fv))
				for t in [0, 1, 2, 0, 2, 3]:
					st.set_normal(n)
					st.set_uv(tex[t])
					st.add_vertex(pts[t])
		return
	for i in [0, 1, 2, 0, 2, 3]:
		st.set_normal(n)
		st.set_uv(uv[i])
		st.add_vertex(v[i])

func _buildings_mesh() -> void:
	var groups := {}
	var styles := ["f_gray", "f_blue", "f_beige", "f_gray", "f_white", "f_brick"]
	var roof := mat("snow", 0.15, Color(0.8, 0.82, 0.9))
	var shed := mat("brick", 0.5, Color(0.95, 0.85, 0.8))
	var near_done := 0
	for b in data.buildings:
		var poly := _poly(b)
		var base: float = b.y
		var lo: float = b.lo
		var h := _height(b) + base
		var k := "%d,%d" % [floori(poly[0].x / 96.0), floori(poly[0].y / 96.0)]
		var style: String = styles[int(b.id) % styles.size()]
		if b.f <= 2:
			style = "f_brick" if int(b.id) % 2 else "f_white"
		var wall_mat: Material = _facade(style)
		var sp: String = b.get("s", "")
		if sp == "canopy" or sp == "site":      # навесы и стройки рисуются отдельно
			if sp == "canopy":
				_canopy(groups, k, poly, base, roof)
			continue
		var tag := ""
		if sp in ["kinder", "school", "hospital", "church"]:
			style = {"kinder": "f_white", "school": "f_brick", "hospital": "f_white", "church": "f_white"}[sp]
			var tint: Color = {"kinder": Color(1.25, 0.95, 0.65), "school": Color(1.1, 0.95, 0.8), "hospital": Color(0.8, 1.05, 1.0), "church": Color(1.2, 1.15, 1.05)}[sp]
			wall_mat = _tinted(style, tint)
			tag = sp
		elif b.f >= 9:      # новые высотки
			var j := int(b.id) % 3
			style = ["f_white", "f_beige", "f_gray"][j]
			wall_mat = _tinted(style, [Color(0.75, 0.9, 1.2), Color(1.2, 0.85, 0.65), Color(1.05, 1.05, 1.1)][j])
			tag = "tall%d" % j
		if sp == "tp":
			wall_mat = mat("brick", 0.5, Color(0.85, 0.7, 0.6))
			tag = "tp"
		var colour := String(b.get("c", ""))
		if colour != "" and b.k != "garage" and Color.html_is_valid(colour) or COLOURS.has(colour):
			if b.k != "garage":
				var c: Color = COLOURS.get(colour, Color.html(colour) if Color.html_is_valid(colour) else Color.WHITE)
				style = "f_brick" if String(b.get("m", "")) == "brick" else "f_white"
				wall_mat = _tinted(style, c.lerp(Color.WHITE, 0.25) * 1.15)
				tag = "c" + colour
		if b.k == "garage":
			wall_mat = shed
		elif b.k == "ruin":
			wall_mat = mat("silicate", 0.4, Color(0.55, 0.52, 0.5))
		var st := _tool(groups, k + ("g" if b.k == "garage" else ("r" if b.k == "ruin" else style)) + tag, wall_mat)
		var area := 0.0
		for i in poly.size():
			area += poly[i - 1].cross(poly[i])
		var shift := float(int(b.id) % 4) / 4.0
		for i in poly.size():
			var a := poly[i - 1]
			var c := poly[i]
			var len := a.distance_to(c)
			if len < 0.2:
				continue
			var d := (c - a) / len
			var n := Vector3(d.y, 0, -d.x) * (1.0 if area > 0 else -1.0)
			var u := maxf(1.0, roundf(len / 3.0)) / 4.0 if len > 2.0 else len / 12.0
			var vv := float(b.f) / 4.0
			_quad(st, [Vector3(a.x, base + 0.6, a.y), Vector3(c.x, base + 0.6, c.y), Vector3(c.x, h, c.y), Vector3(a.x, h, a.y)],
				[Vector2(shift, vv), Vector2(shift + u, vv), Vector2(shift + u, 0), Vector2(shift, 0)], n)
			_quad(_tool(groups, k + "base", mat("concrete", 0.5, Color(0.5, 0.48, 0.46))), [Vector3(a.x, lo, a.y), Vector3(c.x, lo, c.y), Vector3(c.x, base + 0.6, c.y), Vector3(a.x, base + 0.6, a.y)],
				[Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN], n)
		var tris := Geometry2D.triangulate_polygon(poly)
		var rt := _tool(groups, k + "roof", roof)
		for i in tris:
			rt.set_normal(Vector3.UP)
			rt.set_uv(poly[i] * 0.1)
			rt.add_vertex(Vector3(poly[i].x, h + 0.02, poly[i].y))
		if String(b.get("r", "")) in ["gabled", "hipped"]:
			_pitched_roof(groups, k, poly, h, b)
		elif b.k == "house" and b.f >= 4:
			_rooftop(poly, h, int(b.id))
		var centre := Vector2.ZERO
		for p in poly:
			centre += p / poly.size()
		var at := Vector3(centre.x, 0, centre.y)
		if b.k == "house" and sp == "" and b.f > 2 and off_route(at) < 60.0 and near_done < 60:
			near_done += 1
			_entrances(poly, area, h, b.a, base)
	var two: StandardMaterial3D = roof.duplicate()
	two.cull_mode = BaseMaterial3D.CULL_DISABLED
	for key in groups:
		if key.ends_with("roof"):
			groups[key][1] = two
		elif groups[key][1] is StandardMaterial3D:
			var m: StandardMaterial3D = groups[key][1]
			m.cull_mode = BaseMaterial3D.CULL_DISABLED
	_commit(groups)

## Подъезды, козырьки, свет и адрес на домах вдоль пути.
func _entrances(poly: PackedVector2Array, area: float, _h2: float, addr: String, _base: float) -> void:
	var best := -1
	var score := 1e9
	for i in poly.size():
		var a := poly[i - 1]
		var c := poly[i]
		if a.distance_to(c) < 10.0:
			continue
		var m := (a + c) / 2
		var s := off_route(Vector3(m.x, 0, m.y))
		if s < score:
			score = s
			best = i
	if best < 0:
		return
	var a := poly[best - 1]
	var c := poly[best]
	var len := a.distance_to(c)
	var d := (c - a) / len
	var n2 := Vector2(d.y, -d.x) * (1.0 if area > 0 else -1.0)
	var n := Vector3(n2.x, 0, n2.y)
	var yaw := atan2(n.x, n.z)
	var count := maxi(1, int(len / 18.0))
	if mapped.any(func(e): return Geometry2D.get_closest_point_to_segment(e, a, c).distance_to(e) < 12.0):
		count = 0
	for i in count:
		var q := a.lerp(c, (i + 0.5) / count)
		var r := Node3D.new()
		r.position = Vector3(q.x, 0, q.y)
		r.rotation.y = yaw
		add_child(r)
		box(Vector3(0, 1.1, 0.08), Vector3(1.4, 2.2, 0.12), mat("metal", 0.7, Color(0.55, 0.42, 0.35)), false, r)
		box(Vector3(0, 2.45, 0.6), Vector3(2.2, 0.14, 1.3), mat("concrete", 0.6), false, r)
		box(Vector3(0, 2.57, 0.6), Vector3(2.15, 0.1, 1.25), mat("snow", 0.8), false, r)
		if off_route(r.position) < 30.0:
			omni(Vector3(0, 2.2, 0.7), Color(1, 0.75, 0.4), 1.2, 6, r)
	if addr != "":
		var q := a.lerp(c, 0.06)
		var p := Vector3(q.x, 2.6, q.y) + n * 0.12
		var tx := addr.replace("улица ", "ул. ").replace(" улица", " ул.")
		var plate := box(p, Vector3(clampf(tx.length() * 0.13, 1.0, 3.6), 0.4, 0.05), flat(Color(0.07, 0.14, 0.42), 0.5, 0.25))
		plate.rotation.y = yaw
		label(tx, p + n * 0.035, 38, Color.WHITE, null, yaw)

# ── общежитие и забор
func _fence_and_dorm() -> void:
	var others: Array = []
	for b in data.buildings:
		others.append(_poly(b))
	dorm = Node3D.new()
	dorm.position = DORM
	dorm.rotation.y = DORM_YAW
	add_child(dorm)
	cur = dorm
	no_block = true
	school()
	for x in [-18.0, 6.0, 28.0]:   # холодный лунный свет на фасаде
		omni(Vector3(x, 8.0, 19.0), Color(0.5, 0.62, 0.9), 1.3, 22)
	no_block = false
	cur = null
	var rect := PackedVector2Array()
	for p in [Vector3(-39.5, 0, -8), Vector3(39.5, 0, -8), Vector3(39.5, 0, 8), Vector3(-30, 0, 8), Vector3(-30, 0, 12), Vector3(-39.5, 0, 12)]:
		var w := dw(p)
		rect.append(Vector2(w.x, w.z))
	block_poly(rect, 0.4)
	# жестяной забор с дырой
	var corners := [Vector3(-52, 0, -15), Vector3(47, 0, -15), Vector3(47, 0, 22), Vector3(-52, 0, 22)]
	for s in 4:
		var a: Vector3 = corners[s]
		var b: Vector3 = corners[(s + 1) % 4]
		var n := int(a.distance_to(b) / 0.8)
		for i in n:
			var l := a.lerp(b, (i + 0.5) / n)
			if s == 2 and l.x > 6.0 and l.x < 12.5:
				continue
			var w := dw(l)
			var inside := false
			for poly in others:
				if absf(poly[0].x - w.x) < 60.0 and Geometry2D.is_point_in_polygon(Vector2(w.x, w.z), poly):
					inside = true
					break
			if inside:
				continue
			var yaw := DORM_YAW + (0.0 if s % 2 == 0 else PI / 2)
			var r := Node3D.new()
			r.position = w
			r.rotation.y = yaw
			add_child(r)
			var tin := mat("metal", 0.5, Color(1.5, 1.75, 2.0) if i % 7 else Color(1.9, 1.3, 1.0))
			var panel := box(Vector3(0, 1.0, 0), Vector3(0.81, 2.0 + 0.06 * (i % 3), 0.05), tin, false, r)
			no_block = true
			collide(panel, Vector3(0.85, 2.2, 0.2))
			no_block = false
			for k in 3:
				box(Vector3(-0.26 + k * 0.26, 1.0, 0.045), Vector3(0.07, 2.0, 0.035), tin, false, r)
			var c := Vector2i(roundi(w.x / cell), roundi(w.z / cell))
			if astar.region.has_point(c):
				astar.set_point_solid(c, true)
	var sign_at := dw(Vector3(0, 1.4, 22.1))
	label("СТОЙ! АВАРИЙНОЕ ЗДАНИЕ", sign_at, 60, Color(0.8, 0.1, 0.1), null, DORM_YAW)
	spots["window"] = dw(Vector3(11.5, 0, 8.6))
	spots["sill"] = dw(Vector3(11.5, 0, 8.1))
	spots["crate"] = dw(Vector3(-44, 0, 9))
	spots["ghost"] = dw(Vector3(3.7, 3.9, 7.8))
	spots["end"] = dw(Vector3(3.0, 0.1, 18))

## Киоск и остановка из сюжета стоят там, где на карте настоящие.
func _plan_spots(extras: Extras) -> void:
	spots["start"] = START
	var shop := Vector2(-356, -228)
	var stop := Vector2(-246, -250)
	var door: Vector3 = extras.shopfront(shop, "ПРОДУКТЫ «КАСКАД»", Color(0.5, 0.07, 0.07))
	data.poi = data.poi.filter(func(p): return p.n != "Каскад" and not (p.k == "stop" and Vector2(p.x, p.z).distance_to(stop) < 15.0))
	spots["kiosk"] = _on_grid(door)
	var pl: Array = extras.stop_place(stop)
	extras.stop(stop, "Борисенко, 104")
	spots["stop"] = _on_grid(Vector3(pl[0].x, 0, pl[0].y))
	route = path(START, spots["kiosk"])
	route.append_array(path(spots["kiosk"], spots["stop"]))
	var from := route.size()
	route.append_array(path(spots["stop"], spots["gate"]))
	spots["walk"] = route[from + (route.size() - from) * 2 / 5]
	var i := from + (route.size() - from) * 7 / 10
	spots["yardman"] = _on_grid(route[i] + Vector3(2, 0, 2))

func _on_grid(p: Vector3) -> Vector3:
	var c := _free(Vector2i(roundi(p.x / cell), roundi(p.z / cell)))
	return Vector3(c.x * cell, 0, c.y * cell)

# ── дороги
func _roads() -> void:
	var groups := {}
	var main_mat := decal_mat("road")
	main_mat.transparency = BaseMaterial3D.TRANSPARENCY_DISABLED
	main_mat.albedo_color = Color(0.66, 0.65, 0.68)
	var side_mat := mat("walk", 0.4, Color(0.82, 0.84, 0.92))
	var path_mat := mat("snow", 0.6, Color(0.66, 0.67, 0.74))
	var cross := flat(Color(0.72, 0.72, 0.68))
	for r in data.roads:
		var w: float = r.w
		var big := w >= 6.0
		var y := 0.05 + w * 0.005
		var m: Material = main_mat if big else (side_mat if w >= 3.0 else path_mat)
		var run := 0.0
		for i in range(1, r.p.size()):
			var a := v3(r.p[i - 1], y)
			var b := v3(r.p[i], y)
			var len := a.distance_to(b)
			if len < 0.05:
				continue
			var d := (b - a) / len
			var s := Vector3(-d.z, 0, d.x) * w / 2
			var key := "%d,%d,%d" % [floori(a.x / 96.0), floori(a.z / 96.0), int(w >= 3.0) + int(big)]
			var st := _tool(groups, key, m)
			var a2 := a - d * minf(w * 0.25, 1.5)
			var b2 := b + d * minf(w * 0.25, 1.5)
			_quad(st, [a2 - s, b2 - s, b2 + s, a2 + s], [Vector2(0, run / 16.0), Vector2(0, (run + len) / 16.0), Vector2(1, (run + len) / 16.0), Vector2(1, run / 16.0)], Vector3.UP)
			run += len
			if r.n != "":
				var seg := [Vector2(a.x, a.z), Vector2(b.x, b.z), String(r.n)]
				var steps := int(len / 20.0) + 1
				for k in steps + 1:
					var q := a.lerp(b, float(k) / steps)
					var cellk := Vector2i(floori(q.x / 40.0), floori(q.z / 40.0))
					if not _named.has(cellk):
						_named[cellk] = []
					if not _named[cellk].has(seg):
						_named[cellk].append(seg)
	for key in groups:
		var two: StandardMaterial3D = groups[key][1].duplicate()
		two.cull_mode = BaseMaterial3D.CULL_DISABLED
		groups[key][1] = two
	_commit(groups)

func _trams() -> void:
	drape = true
	var groups := {}
	var rail := mat("metal", 1.0, Color(0.85, 0.85, 0.9))
	var best := 1e9
	var spot := Vector3.ZERO
	var dir := Vector3.FORWARD
	for line in data.trams:
		for i in range(1, line.size()):
			var a := v3(line[i - 1], 0.13)
			var b := v3(line[i], 0.13)
			var len := a.distance_to(b)
			if len < 0.1:
				continue
			var d := (b - a) / len
			var s := Vector3(-d.z, 0, d.x)
			for o in [-0.76, 0.76]:
				var st := _tool(groups, "%d,%d" % [floori(a.x / 96.0), floori(a.z / 96.0)], rail)
				_quad(st, [a + s * (o - 0.06), b + s * (o - 0.06), b + s * (o + 0.06), a + s * (o + 0.06)], [Vector2.ZERO, Vector2.RIGHT, Vector2.ONE, Vector2.DOWN], Vector3.UP)
			if len > 16.0 and a.length() < best:
				best = a.length()
				spot = a.lerp(b, 0.5)
				dir = d
	_commit(groups)
	drape = false
	if best < 1e9:    # трамвай на путях
		bus(Vector3(spot.x, 0, spot.z), atan2(dir.x, dir.z), "ТРАМВАЙ 7", Color(0.6, 0.08, 0.06))

# ── фонари и таблички с названиями улиц
func _lamps_and_signs() -> void:
	var blue := flat(Color(0.07, 0.14, 0.42), 0.5, 0.25)
	var signs: Array = []
	var lamps: Array = []
	for r in data.roads:
		if r.w < 4.0 or (r.n == "" and off_route(v3(r.p[0])) > 40.0):
			continue
		var run := 10.0
		var run_sign := 50.0
		for i in range(1, r.p.size()):
			var a := v3(r.p[i - 1])
			var b := v3(r.p[i])
			var len := a.distance_to(b)
			if len < 0.1:
				continue
			var d := (b - a) / len
			var s := Vector3(-d.z, 0, d.x)
			while run < len:
				var p: Vector3 = a + d * run + s * (r.w / 2 + 0.9)
				run += 34.0
				if _is_free(p) and not lamps.any(func(q): return q.distance_to(p) < 20.0):
					var lit := off_route(p) < 22.0
					if r.n != "" or lit:
						lamps.append(p)
						group_at(p)
						lamp(p, lit, -s)
						cur = null
			run -= len
			while run_sign < len:
				var p: Vector3 = a + d * run_sign - s * (r.w / 2 + 1.2)
				run_sign += 150.0
				if r.n == "" or not _is_free(p) or signs.any(func(q): return q.distance_to(p) < 45.0):
					continue
				signs.append(p)
				var yaw := atan2(-d.z, d.x)
				group_at(p)
				box(p + Vector3(0, 1.3, 0), Vector3(0.08, 2.6, 0.08), mat("metal"))
				var tx: String = r.n.replace("улица ", "ул. ").replace(" улица", " ул.")
				var plate := box(p + Vector3(0, 2.75, 0), Vector3(clampf(tx.length() * 0.13, 1.2, 3.4), 0.44, 0.06), blue)
				plate.rotation.y = yaw
				var n := Vector3(sin(yaw), 0, cos(yaw))
				label(tx, p + Vector3(0, 2.75, 0) + n * 0.036, 44, Color.WHITE, null, yaw)
				label(tx, p + Vector3(0, 2.75, 0) - n * 0.036, 44, Color.WHITE, null, yaw + PI)
				cur = null
			run_sign -= len

# ── деревья
func _tree_proto(kind: String) -> Array:
	if _proto.has(kind):
		return _proto[kind]
	var out: Array = []
	var st := SurfaceTool.new()
	var bm := BoxMesh.new()
	if kind == "bare":
		bm.size = Vector3.ONE
		st.append_from(bm, 0, Transform3D(Basis.from_scale(Vector3(0.16, 4.6, 0.16)), Vector3(0, 2.3, 0)))
		for k in 14:
			var a := k * 2.4
			var y := 2.0 + k * 0.2
			var d := Vector3(cos(a), 0.7 + (k % 3) * 0.25, sin(a)).normalized()
			var l := 1.7 - k * 0.07
			st.append_from(bm, 0, Transform3D(Basis.looking_at(d).scaled_local(Vector3(0.045, 0.045, l)), Vector3(0, y, 0) + d * l / 2))
		out.append([st.commit(), flat(Color(0.17, 0.14, 0.13))])
	else:
		bm.size = Vector3(0.18, 4.4, 0.18)
		st.append_from(bm, 0, Transform3D(Basis(), Vector3(0, 2.2, 0)))
		out.append([st.commit(), flat(Color(0.16, 0.12, 0.09))])
		var nd := SurfaceTool.new()
		var card := _bough()
		for t in 9:
			var f := t / 8.0
			var ln := lerpf(1.9, 0.45, f)
			for i in 6:
				var a := i * TAU / 6 + t * 0.9
				var dir := Vector3(cos(a), f * 0.3 - 0.1, sin(a)).normalized()
				var side := dir.cross(Vector3.UP).normalized()
				nd.append_from(card, 0, Transform3D(Basis(dir * ln, side.cross(dir).normalized() * ln, side * ln), Vector3(0, 0.6 + f * 4.0, 0)))
		out.append([nd.commit(), decal_mat("fir", Color(0.62, 0.75, 0.75), true)])
	_proto[kind] = out
	return out

func _trees() -> void:
	var chunks := {}
	for a in data.areas:
		if not a.k in ["wood", "scrub"]:
			continue
		var poly := _poly(a)
		var lo := poly[0]
		var hi := poly[0]
		for p in poly:
			lo = lo.min(p)
			hi = hi.max(p)
		var step := 9.0 if a.k == "wood" else 13.0
		var x := lo.x
		while x < hi.x:
			var z := lo.y
			while z < hi.y:
				var q := Vector2(x + randf_range(-3, 3), z + randf_range(-3, 3))
				var at := Vector3(q.x, 0, q.y)
				if Geometry2D.is_point_in_polygon(q, poly) and _is_free(at) and off_route(at) > 5.0:
					var kind := "fir" if randf() < 0.16 else "bare"
					var key := [floori(q.x / 128.0), floori(q.y / 128.0), kind]
					if not chunks.has(key):
						chunks[key] = []
					chunks[key].append(Transform3D(Basis(Vector3.UP, randf() * TAU).scaled(Vector3.ONE * randf_range(0.7, 1.35)), on_ground(at)))
				z += step
			x += step
	for key in chunks:
		var centre := on_ground(Vector3(key[0] * 128.0 + 64.0, 0, key[1] * 128.0 + 64.0))
		var shifted: Array = []
		for t in chunks[key]:
			shifted.append(Transform3D(t.basis, t.origin - centre))
		for part in _tree_proto(key[2]):
			var mm := MultiMesh.new()
			mm.transform_format = MultiMesh.TRANSFORM_3D
			mm.mesh = part[0]
			mm.instance_count = shifted.size()
			for i in shifted.size():
				mm.set_instance_transform(i, shifted[i])
			var mi := MultiMeshInstance3D.new()
			mi.multimesh = mm
			mi.material_override = part[1]
			mi.position = centre
			mi.visibility_range_end = 260.0
			still.add_child(mi)

# ── дворы, машины
func _mid(poly: PackedVector2Array) -> Vector3:
	var c := Vector2.ZERO
	for p in poly:
		c += p / poly.size()
	return Vector3(c.x, 0, c.y)

func _cars() -> void:
	var paint := [Color(0.85, 0.86, 0.88), Color(0.05, 0.05, 0.06), Color(0.45, 0.46, 0.5), Color(0.1, 0.2, 0.4), Color(0.5, 0.07, 0.08), Color(0.2, 0.3, 0.22)]
	var list: Array = []
	for a in data.areas:
		if a.k == "parking":
			var poly := _poly(a)
			var mid := _mid(poly)
			var best := 0.0
			var dir := Vector2.RIGHT
			for i in poly.size():
				if poly[i - 1].distance_to(poly[i]) > best:
					best = poly[i - 1].distance_to(poly[i])
					dir = (poly[i] - poly[i - 1]).normalized()
			var count := clampi(int(best / 3.4), 1, 5)
			for i in count:
				var p := mid + Vector3(dir.x, 0, dir.y) * (i - (count - 1) / 2.0) * 3.0
				if _is_free(p) and not route.any(func(q): return Vector2(q.x - p.x, q.z - p.z).length() < 4.0):
					list.append([off_route(p), p, atan2(dir.x, dir.y) + PI / 2])
	list.sort_custom(func(a, b): return a[0] < b[0])
	for i in mini(list.size(), 130):
		car("japan" if i % 5 else ("buhanka" if i % 10 else "zhiguli"), list[i][1], list[i][2], paint[(i * 7) % paint.size()])

# ── двор, откуда всё начинается
func _start_yard() -> void:
	var free := func(off: Vector3) -> Vector3:
		var p := START + off
		var c := _free(Vector2i(roundi(p.x / cell), roundi(p.z / cell)))
		return Vector3(c.x * cell, 0, c.y * cell)
	spots["tree"] = free.call(Vector3(6, 0, 8))
	spots["dima"] = free.call(Vector3(-10, 0, -6))
	spots["katya"] = free.call(Vector3(10, 0, -8))
	spots["lera"] = spots["tree"] + Vector3(0, 0, 3.4)
	group_at(START)
	fir(spots["tree"], true)
	for i in 3:
		var q: Vector3 = spots["dima"] + Vector3(-4.0, 0, -3.4 + i * 3.4)
		if _is_free(q):
			box(q + Vector3(0, 1.25, 0), Vector3(4, 2.5, 3.3), mat("brick", 0.6), true)
			box(q + Vector3(2.02, 1.05, 0), Vector3(0.08, 2.1, 2.6), mat("metal", 0.6, Color(0.6, 0.35, 0.3)))
			box(q + Vector3(0, 2.6, 0), Vector3(4.2, 0.2, 3.35), mat("snow", 0.4))
	swing(spots["katya"] + Vector3(2.5, 0, -1))
	bench(spots["tree"] + Vector3(-5, 0, 0), PI / 2)
	sandbox(spots["tree"] + Vector3(6, 0, 3))
	for b in [[0.5, 0.45], [0.35, 1.12], [0.24, 1.62]]:
		var sm := SphereMesh.new()
		sm.radius = b[0]
		sm.height = b[0] * 2
		mesh(sm, spots["tree"] + Vector3(-4, b[1], 5), mat("snow", 0.8))
	var bits := [[], [], []]
	for i in 500:
		var q: Vector3 = spots["tree"] + Vector3(randfn(0, 3.0), 0.04, randfn(0, 3.0))
		bits[i % 3].append(Transform3D(Basis(Vector3.UP, randf() * TAU), q))
	var bm := BoxMesh.new()
	bm.size = Vector3(0.06, 0.006, 0.035)
	for c in 3:
		scatter(bm, flat([Color(0.9, 0.1, 0.2), Color(1, 0.8, 0.1), Color(0.1, 0.7, 0.4)][c], 0.8), bits[c])
	cur = null

func _route_props() -> void:
	var b := beside(0.45, 5.0)
	dumpster(b)
	# гирлянды над путём
	var cols := [Color(1, 0.25, 0.2), Color(1, 0.8, 0.2), Color(0.3, 1, 0.5), Color(0.3, 0.7, 1)]
	var bulbs: Array = [[], [], [], []]
	for f in [0.22, 0.47, 0.7]:
		var i := int(f * (route.size() - 1))
		var d: Vector3 = (route[mini(i + 2, route.size() - 1)] - route[maxi(i - 2, 0)]).normalized()
		var s := Vector3(-d.z, 0, d.x)
		for k in 34:
			var t := (k - 16.5) / 16.5
			bulbs[k % 4].append(Transform3D(Basis(), route[i] + s * t * 5.0 + Vector3(0, 4.9 - 0.45 * (1.0 - t * t), 0)))
	var bulb := SphereMesh.new()
	bulb.radius = 0.06
	bulb.height = 0.12
	bulb.radial_segments = 6
	bulb.rings = 3
	for c in 4:
		scatter(bulb, flat(cols[c], 1.0, 3.0), bulbs[c])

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

func lamp(p: Vector3, lit := true, side := Vector3.RIGHT) -> void:
	box(p + Vector3(0, 2.6, 0), Vector3(0.14, 5.2, 0.14), mat("concrete", 1.0), true)
	var dx := side * 0.5
	box(p + Vector3(0, 5.15, 0) + dx, Vector3(0.12, 0.08, 0.12) + side.abs() * 1.0, mat("metal"))
	box(p + Vector3(0, 5.08, 0) + dx * 2, Vector3(0.35, 0.14, 0.25), flat(Color(1.0, 0.7, 0.35), 1, 3.0))
	if lit:
		omni(p + Vector3(0, 4.8, 0) + dx * 2, Color(1.0, 0.68, 0.35), 2.2, 11)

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

func bus(p: Vector3, yaw: float, title := "31  УЛ. БОРИСЕНКО", body := Color(0.78, 0.5, 0.08)) -> void:
	var r := Node3D.new()
	r.position = p
	r.rotation.y = yaw
	add_child(r)
	var paint := flat(body, 0.35, 0.0, 0.3)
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
	label(title, Vector3(0, 2.8, 4.32), 44, Color(0.1, 0.1, 0.1), r)
	collide(r, Vector3(2.4, 2.8, 8.6), Vector3(0, 1.4, 0))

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

func chimneys() -> void:
	for a in [[-640.0, -600.0, 150.0], [-590.0, -650.0, 170.0], [-700.0, -560.0, 130.0]]:
		group_at(Vector3(a[0], 0, a[1]))
		for k in 7:
			var cm := CylinderMesh.new()
			cm.top_radius = 5.0 - (k + 1) * 0.28
			cm.bottom_radius = 5.0 - k * 0.28
			cm.height = a[2] / 7
			mesh(cm, Vector3(a[0], a[2] / 14 + k * a[2] / 7, a[1]), far_mat(Color(0.45, 0.07, 0.06) if k % 2 == 0 else Color(0.5, 0.5, 0.55)))
		box(Vector3(a[0], a[2] + 0.4, a[1]), Vector3(1.6, 1.6, 1.6), flat(Color(1, 0.1, 0.05), 1.0, 5.0))
		for k in 9:   # дым по ветру
			var sm := SphereMesh.new()
			sm.radius = 5.0 + k * 2.0
			sm.height = sm.radius * 1.5
			sm.radial_segments = 12
			sm.rings = 6
			mesh(sm, Vector3(a[0] + k * 11.0, a[2] + 4 + k * 5.0, a[1]), far_mat(Color(0.3, 0.3, 0.38, 0.5 - k * 0.045)))
		cur = null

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

func _heap(at: Vector3, count: int, spread: float) -> void:
	var brick_mat := mat("silicate", 1.2, Color(0.72, 0.68, 0.64))
	var wood := mat("wood", 1.5, Color(0.5, 0.42, 0.36))
	for k in count:
		var off := Vector3(randfn(0, spread), 0, randfn(0, spread * 0.6))
		var top := maxf(0.0, 1.0 - Vector2(off.x, off.z).length() / (spread * 2.2)) * spread * 0.75
		var m := box(at + off + Vector3(0, randf_range(0.05, 0.1 + top), 0),
			Vector3(randf_range(0.2, 0.8), randf_range(0.12, 0.26), randf_range(0.15, 0.45)), wood if k % 6 == 0 else brick_mat)
		m.rotation = Vector3(randf_range(-0.6, 0.6), randf() * TAU, randf_range(-0.6, 0.6))

func make_crate(p: Vector3) -> Node3D:
	var r := Node3D.new()
	r.position = p
	add_child(r)
	box(Vector3(0, 0.35, 0), Vector3(0.75, 0.7, 0.75), mat("wood", 1.4), false, r)
	for y in [0.04, 0.66]:
		box(Vector3(0, y, 0), Vector3(0.8, 0.08, 0.8), mat("wood", 2.0, Color(0.7, 0.6, 0.5)), false, r)
	return r

# ── наполнение города

func school() -> void:
	var c := Vector3.ZERO
	var br := mat("silicate", 0.4, Color(0.82, 0.8, 0.76))
	var wood := mat("wood", 1.0, Color(0.4, 0.33, 0.27))
	var black := flat(Color(0.006, 0.007, 0.01), 1.0)
	var glass := flat(Color(0.03, 0.045, 0.07), 0.05, 0.0, 0.8)
	seed(102)
	box(c + Vector3(5, 7.3, 0), Vector3(68, 14.6, 15), br, true)
	box(c + Vector3(5, 14.7, 0), Vector3(68.4, 0.25, 15.4), mat("concrete", 0.5))
	box(c + Vector3(5, 14.9, 0), Vector3(68.2, 0.18, 15.2), mat("snow", 0.3))
	box(c + Vector3(5, 0.4, 0), Vector3(68.2, 0.8, 15.2), mat("concrete", 0.5, Color(0.55, 0.52, 0.5)))
	for f in 5:
		for i in 26:
			var x := -27.5 + i * 2.6
			var y := 2.2 + f * 2.8
			if f == 0 and (absf(x) < 2.2 or i == 15):
				continue
			var kind := randi() % 6
			box(c + Vector3(x, y, 7.53), Vector3(1.4, 1.65, 0.06), wood)
			box(c + Vector3(x, y, 7.57), Vector3(1.22, 1.47, 0.04), glass if kind == 5 else black)
			box(c + Vector3(x, y - 0.9, 7.62), Vector3(1.6, 0.09, 0.22), mat("concrete", 1.0))
			if kind != 2:   # остатки переплёта
				var v := box(c + Vector3(x - 0.1, y - (0.0 if kind > 2 else 0.35), 7.61), Vector3(0.07, 1.47 if kind > 2 else 0.8, 0.03), wood)
				v.rotation.z = 0.0 if kind > 2 else randf_range(-0.4, 0.4)
				box(c + Vector3(x, y + 0.3, 7.61), Vector3(1.22, 0.06, 0.03), wood)
			if kind == 1:
				for k in 2:
					var bd := box(c + Vector3(x, y - 0.3 + k * 0.55, 7.65), Vector3(1.55, 0.2, 0.05), mat("wood", 1.5))
					bd.rotation.z = randf_range(-0.35, 0.35)
			if (i * 3 + f) % 7 == 2 and f > 0:   # ржавые балконы
				box(c + Vector3(x, y - 1.05, 8.1), Vector3(1.9, 0.14, 1.1), mat("concrete", 0.8))
				for k in 9:
					box(c + Vector3(x - 0.9 + k * 0.225, y - 0.55, 8.6), Vector3(0.035, 0.9, 0.035), mat("metal", 1.5, Color(0.8, 0.5, 0.35)))
				box(c + Vector3(x, y - 0.1, 8.6), Vector3(1.9, 0.06, 0.06), mat("metal", 1.5, Color(0.8, 0.5, 0.35)))
	_collapse(c + Vector3(-20, 0, 0))
	# трещины от обрушенного угла
	for crack in [[-28.4, 13.8, 16], [-26.2, 11.0, 12], [-27.8, 6.5, 10]]:
		var q := Vector2(crack[0], crack[1])
		for k in int(crack[2]):
			var to := q + Vector2(randf_range(-0.15, 0.55), -randf_range(0.2, 0.7))
			var seg := box(c + Vector3((q.x + to.x) / 2, (q.y + to.y) / 2, 5.025), Vector3(q.distance_to(to), 0.035, 0.012), black)
			seg.rotation.z = (to - q).angle()
			q = to
	# крыльцо и дверь
	box(c + Vector3(0, 1.4, 7.6), Vector3(2.4, 2.8, 0.12), mat("wood", 0.8, Color(0.5, 0.4, 0.35)))
	box(c + Vector3(0, 3.1, 8.4), Vector3(3.6, 0.18, 1.8), mat("concrete", 0.7))
	box(c + Vector3(0, 3.25, 8.4), Vector3(3.5, 0.14, 1.7), mat("snow", 0.6))
	for k in 5:
		box(c + Vector3(0, 0.5 + k * 0.5, 7.72), Vector3(2.3, 0.07, 0.05), mat("metal"))
	label("ОБЩЕЖИТИЕ № 7", c + Vector3(0, 3.75, 7.7), 88, Color(0.16, 0.14, 0.13))
	box(c + Vector3(2.75, 2.0, 7.55), Vector3(1.5, 0.55, 0.05), flat(Color(0.08, 0.16, 0.45)))
	label("ул. Борисенко\n102а", c + Vector3(2.75, 2.0, 7.59), 34, Color.WHITE)
	# низкое окно, через которое лезут
	box(c + Vector3(11.5, 1.9, 7.57), Vector3(1.5, 1.4, 0.05), flat(Color(0.0, 0.0, 0.0), 1.0))
	window_board = box(c + Vector3(11.5, 1.25, 7.7), Vector3(1.7, 0.1, 0.25), mat("wood", 1.0))
	for i in 90:   # потёки и плесень
		var big := randf_range(1.2, 3.2)
		quad(c + Vector3(randf_range(-27.5, 37.5), randf_range(0.8, 13.0), 7.512 + i * 0.0002), Vector2(big, big * randf_range(1.0, 1.9)), decal_mat("stain" if i % 3 else "mold", Color(1, 1, 1, 0.8)))
	for p in [Vector3(5, 0, 9.1), Vector3(22, 0, 10.0), Vector3(-6, 0, 9.1), Vector3(33, 0, 9.4)]:
		_heap(c + p, 22, 0.9)
	label("НЕ ХОДИ", c + Vector3(-7.5, 1.5, 7.7), 130, Color(0.55, 0.06, 0.04)).rotation.z = 0.08
	label("6:07", c + Vector3(6.2, 3.55, 7.7), 150, Color(0.6, 0.07, 0.04)).rotation.z = -0.1
	randomize()
	omni(c + Vector3(0, 4.5, 11), Color(0.45, 0.55, 0.8), 1.0, 14)
	omni(c + Vector3(-34, 6.0, 12), Color(0.5, 0.6, 0.85), 1.2, 14)
	for f in 5:
		for i in 26:
			box(c + Vector3(-27.5 + i * 2.6, 2.2 + f * 2.8, -7.53), Vector3(1.3, 1.55, 0.06), black)
	label("ТИХАЯ\nНЕ СПИТ", c + Vector3(-33, 8.2, -7.0), 190, Color(0.85, 0.35, 0.2))

func _collapse(c: Vector3) -> void:
	var br := mat("silicate", 0.4, Color(0.78, 0.76, 0.72))
	var slab := mat("concrete", 0.6, Color(0.75, 0.72, 0.68))
	var rust := mat("metal", 2.0, Color(0.75, 0.45, 0.3))
	box(c + Vector3(-13, 7.0, -7.3), Vector3(8, 14.0, 0.4), mat("wall_green", 0.35, Color(0.65, 0.62, 0.55)), true)
	box(c + Vector3(-13, 7.0, -7.6), Vector3(8.2, 14.1, 0.25), br)
	var reach_x := [8.0, 5.6, 4.4, 2.6, 1.8]
	for f in 5:
		var y := 2.9 + f * 2.8
		var w: float = reach_x[f]
		box(c + Vector3(-9 - w / 2, y, -0.2), Vector3(w, 0.24, 14.4), slab)
		box(c + Vector3(-9.06, y - 1.4, -0.2), Vector3(0.12, 2.6, 14.4), mat("wall_blue" if f % 2 else "wall_green", 0.35, Color(0.7, 0.66, 0.6)))
		var hang := box(c + Vector3(-9 - w - 0.5, y - 0.55, randf_range(-1, 2)), Vector3(1.5, 0.18, randf_range(2.5, 5.0)), slab)
		hang.rotation.z = randf_range(0.6, 1.0)
		for k in 9:   # арматура
			var rod := box(c + Vector3(-9 - w - randf_range(0.1, 0.5), y - randf_range(0.0, 0.4), -6.0 + k * 1.6), Vector3(randf_range(0.5, 1.2), 0.035, 0.035), rust)
			rod.rotation = Vector3(0, randf_range(-0.4, 0.4), randf_range(0.2, 1.1))
		for k in 7:   # рваный край стены
			var bx := -9.0 - randf_range(0.0, 0.9)
			box(c + Vector3(bx, y - 2.6 + k * 0.38, 7.35), Vector3(randf_range(0.3, 1.2), 0.3, 0.32), br)
		if f in [1, 2]:   # мебель, оставшаяся в комнатах
			box(c + Vector3(-10.4, y + 0.45, -3.0), Vector3(1.6, 0.5, 0.8), mat("fabric", 2.0, Color(0.35, 0.2, 0.18)))
			box(c + Vector3(-9.6, y + 1.0, -4.0), Vector3(0.9, 1.8, 0.5), mat("wood", 1.5))
	_heap(c + Vector3(-13.0, 0, 3.0), 300, 2.6)
	_heap(c + Vector3(-15.5, 0, 5.0), 60, 1.2)
	for k in 5:
		var big := box(c + Vector3(randf_range(-16, -10), randf_range(0.5, 1.8), randf_range(0.5, 5.0)), Vector3(randf_range(1.6, 3.4), 0.25, randf_range(1.2, 2.4)), slab)
		big.rotation = Vector3(randf_range(-0.5, 0.5), randf() * TAU, randf_range(-0.6, 0.6))
	var n := Node3D.new()
	n.position = c
	(cur if cur else self).add_child(n)
	collide(n, Vector3(7.5, 3, 9), Vector3(-13, 1.5, 1.0))
