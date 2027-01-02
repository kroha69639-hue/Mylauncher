class_name World
extends Node3D
## Общие кирпичики уровней: материалы, коллизии, сетка путей, предметы.
var astar := AStarGrid2D.new()
var cell := 1.0
var things := {}          # id -> {pos, prompt, node, radius}
var cur: Node3D          # куда добавлять детали (по умолчанию в сам уровень)
var drape_y := 0.0
var no_block := false    # не отмечать препятствия (отмечаются отдельно по контуру)
static var _mats := {}

static func mat(tex: String, scale := 0.5, tint := Color.WHITE) -> StandardMaterial3D:
	var key := "%s|%s|%s" % [tex, scale, tint]
	if not _mats.has(key):
		var m := StandardMaterial3D.new()
		m.albedo_texture = load("res://tex/%s.png" % tex)
		m.albedo_color = tint
		m.normal_enabled = true
		m.normal_texture = load("res://tex/%s_n.png" % tex)
		m.uv1_triplanar = true
		m.uv1_world_triplanar = true
		m.uv1_scale = Vector3.ONE * scale
		m.roughness = 0.9
		m.texture_filter = BaseMaterial3D.TEXTURE_FILTER_LINEAR_WITH_MIPMAPS_ANISOTROPIC
		_mats[key] = m
	return _mats[key]

static func flat(c: Color, rough := 0.8, glow := 0.0, metal := 0.0) -> StandardMaterial3D:
	var key := "%s|%s|%s|%s" % [c, rough, glow, metal]
	if not _mats.has(key):
		var m := StandardMaterial3D.new()
		m.albedo_color = c
		m.roughness = rough
		m.metallic = metal
		if c.a < 1.0:
			m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA
		if glow > 0:
			m.emission_enabled = true
			m.emission = c
			m.emission_energy_multiplier = glow
		_mats[key] = m
	return _mats[key]

func height(_x: float, _z: float) -> float:   # высота земли
	return 0.0

func setup_grid(x0: int, z0: int, w: int, h: int, c := 1.0) -> void:
	cell = c
	astar.region = Rect2i(x0, z0, w, h)
	astar.cell_size = Vector2(c, c)
	astar.diagonal_mode = AStarGrid2D.DIAGONAL_MODE_ONLY_IF_NO_OBSTACLES
	astar.update()

func mesh(m: Mesh, pos: Vector3, material: Material, parent: Node3D = null, rot := Vector3.ZERO) -> MeshInstance3D:
	var mi := MeshInstance3D.new()
	mi.mesh = m
	mi.material_override = material
	mi.position = pos
	mi.rotation = rot
	(parent if parent else (cur if cur else self)).add_child(mi)
	return mi

## Брусок: pos — центр. solid = коллизия и препятствие для путей.
func box(pos: Vector3, size: Vector3, material: Material, solid := false, parent: Node3D = null) -> MeshInstance3D:
	var bm := BoxMesh.new()
	bm.size = size
	var mi := mesh(bm, pos, material, parent)
	if solid:
		collide(mi, size)
	return mi

func collide(n: Node3D, size: Vector3, offset := Vector3.ZERO) -> void:
	var b := StaticBody3D.new()
	var s := CollisionShape3D.new()
	var sh := BoxShape3D.new()
	sh.size = size
	s.shape = sh
	s.position = offset
	b.add_child(s)
	n.add_child(b)
	block(n, size, offset, true)

func block(n: Node3D, size: Vector3, offset: Vector3, solid: bool) -> void:
	if no_block:
		return
	var t := global_of(n)
	var c := t * offset
	if c.y - size.y * 0.5 > 1.4 or c.y + size.y * 0.5 < 0.25:
		return
	var ex := (t.basis.x.abs() * size.x + t.basis.z.abs() * size.z) * 0.5
	var pad := 0.25
	for i in range(ceili((c.x - ex.x - pad) / cell), floori((c.x + ex.x + pad) / cell) + 1):
		for j in range(ceili((c.z - ex.z - pad) / cell), floori((c.z + ex.z + pad) / cell) + 1):
			if astar.region.has_point(Vector2i(i, j)):
				astar.set_point_solid(Vector2i(i, j), solid)

func global_of(n: Node3D) -> Transform3D:
	var t := n.transform
	var p := n.get_parent()
	while p != null and p != self:
		t = (p as Node3D).transform * t
		p = p.get_parent()
	return t

func remove_solid(mi: MeshInstance3D) -> void:
	block(mi, (mi.mesh as BoxMesh).size, Vector3.ZERO, false)
	mi.queue_free()

func wall(pos: Vector3, size: Vector3) -> void:   # невидимая граница
	var n := Node3D.new()
	n.position = pos
	add_child(n)
	collide(n, size)

func path(a: Vector3, b: Vector3) -> Array:
	var ia := _free(Vector2i(roundi(a.x / cell), roundi(a.z / cell)))
	var ib := _free(Vector2i(roundi(b.x / cell), roundi(b.z / cell)))
	var out: Array = []
	for p in astar.get_point_path(ia, ib, true):
		out.append(Vector3(p.x, 0, p.y))
	return out

func _free(p: Vector2i) -> Vector2i:
	var r := astar.region
	p = p.clamp(r.position, r.end - Vector2i.ONE)
	for d in 8:
		for i in range(-d, d + 1):
			for j in range(-d, d + 1):
				var q := p + Vector2i(i, j)
				if r.has_point(q) and not astar.is_point_solid(q):
					return q
	return p

func thing(id: String, pos: Vector3, prompt: String, node: Node3D = null, radius := 2.0) -> void:
	things[id] = {"pos": pos, "prompt": prompt, "node": node, "radius": radius}

func take(id: String) -> void:
	if things.has(id):
		if is_instance_valid(things[id].node):
			things[id].node.queue_free()
		things.erase(id)

func label(text: String, pos: Vector3, size := 48, color := Color.WHITE, parent: Node3D = null, yaw := 0.0) -> Label3D:
	var l := Label3D.new()
	l.text = text
	l.font_size = size
	l.pixel_size = 0.005
	l.modulate = color
	l.outline_size = 4
	l.shaded = true
	l.double_sided = false
	l.position = pos
	l.rotation.y = yaw
	(parent if parent else (cur if cur else self)).add_child(l)
	return l

func omni(pos: Vector3, color: Color, energy: float, rng: float, parent: Node3D = null) -> OmniLight3D:
	var l := OmniLight3D.new()
	l.position = pos
	l.light_color = color
	l.light_energy = energy
	l.omni_range = rng
	(parent if parent else (cur if cur else self)).add_child(l)
	return l

## Плоская картинка с прозрачностью (паутина, потёки, ветки).
static func decal_mat(tex: String, tint := Color.WHITE, cut := false) -> StandardMaterial3D:
	var key := "d|%s|%s|%s" % [tex, tint, cut]
	if not _mats.has(key):
		var m := StandardMaterial3D.new()
		m.albedo_texture = load("res://tex/%s.png" % tex)
		m.albedo_color = tint
		m.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA_SCISSOR if cut else BaseMaterial3D.TRANSPARENCY_ALPHA
		m.alpha_scissor_threshold = 0.4
		m.cull_mode = BaseMaterial3D.CULL_DISABLED
		m.roughness = 1.0
		_mats[key] = m
	return _mats[key]

func quad(pos: Vector3, size: Vector2, material: Material, rot := Vector3.ZERO, parent: Node3D = null) -> MeshInstance3D:
	var q := QuadMesh.new()
	q.size = size
	return mesh(q, pos, material, parent, rot)

## Много одинаковых мелочей одним вызовом отрисовки.
func scatter(m: Mesh, material: Material, xforms: Array, parent: Node3D = null) -> void:
	if xforms.is_empty():
		return
	var mm := MultiMesh.new()
	mm.transform_format = MultiMesh.TRANSFORM_3D
	mm.mesh = m
	mm.instance_count = xforms.size()
	for i in xforms.size():
		mm.set_instance_transform(i, xforms[i])
	var mi := MultiMeshInstance3D.new()
	mi.multimesh = mm
	mi.material_override = material
	(parent if parent else (cur if cur else self)).add_child(mi)

## Склеивает неподвижные детали в крупные куски: по одному на материал и участок.
## Это в десятки раз меньше вызовов отрисовки.
func bake(keep: Array, chunk := 20.0) -> void:
	var groups := {}
	var done: Array = []
	_collect(self, Transform3D.IDENTITY, keep, chunk, groups, done)
	for key in groups:
		var st := SurfaceTool.new()
		for e in groups[key][1]:
			st.append_from(e[0], 0, e[1])
		var mi := MeshInstance3D.new()
		mi.mesh = st.commit()
		mi.material_override = groups[key][0]
		add_child(mi)
	for mi in done:
		if mi.get_child_count() == 0:
			mi.queue_free()
		else:
			mi.mesh = null      # остаётся только коллизия

func _collect(n: Node, t: Transform3D, keep: Array, chunk: float, groups: Dictionary, done: Array) -> void:
	for c in n.get_children():
		if c in keep or c is Person or c is Skeleton3D:
			continue
		var ct: Transform3D = t * c.transform if c is Node3D else t
		if c is MeshInstance3D and c.mesh != null and c.material_override != null:
			var at: Vector3 = ct.origin
			var size: Vector3 = c.mesh.get_aabb().size
			if maxf(size.x, size.z) < 60.0:
				var key := "%d|%d|%d" % [c.material_override.get_instance_id(), floori(at.x / chunk), floori(at.z / chunk)]
				if not groups.has(key):
					groups[key] = [c.material_override, []]
				groups[key][1].append([c.mesh, ct])
				done.append(c)
		_collect(c, ct, keep, chunk, groups, done)
