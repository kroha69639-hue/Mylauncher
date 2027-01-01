class_name Person
extends Node3D
## Человек из Microsoft Rocketbox (MIT) с анимациями.
var kind := "boy1"
var skel: Skeleton3D
var ap: AnimationPlayer
var cur := ""
var walk_to: Array = []
var speed := 1.5

static var _cache := {}

## Зимняя одежда: настоящие куртки и штаны с взрослых моделей, перенесённые на детский скелет.
## [донор одежды, цвет шапки]
const LOOK := {
	"boy1": ["wboy1", Color(0.55, 0.07, 0.06)],
	"boy2": ["wboy2", Color(0.07, 0.24, 0.16)],
	"girl1": ["wgirl1", Color(0.8, 0.78, 0.72)],
	"girl2": ["wgirl2", Color.TRANSPARENT],
	"man": ["wman", Color(0.16, 0.13, 0.1)],
}
static var _dressed := {}
var winter := true

static func make(k: String, winter_clothes := true) -> Person:
	var p := Person.new()
	p.kind = k
	p.winter = winter_clothes
	p._build()
	return p

func _build() -> void:
	var m: Node3D = load("res://chars/%s/%s.fbx" % [kind, kind]).instantiate()
	add_child(m)
	skel = m.find_children("*", "Skeleton3D", true, false)[0]
	for mi in m.find_children("*", "MeshInstance3D", true, false):
		mi.extra_cull_margin = 2.0
		for s in mi.mesh.get_surface_count():
			var n: String = mi.mesh.surface_get_material(s).resource_name.to_lower()
			var part := "head" if "head" in n else ("opacity" if "opacity" in n else "body")
			var mat := StandardMaterial3D.new()
			mat.albedo_texture = load("res://chars/%s/%s_color.png" % [kind, part])
			if part == "opacity":
				mat.transparency = BaseMaterial3D.TRANSPARENCY_ALPHA_SCISSOR
				mat.cull_mode = BaseMaterial3D.CULL_DISABLED
			elif ResourceLoader.exists("res://chars/%s/%s_normal.png" % [kind, part]):
				mat.normal_enabled = true
				mat.normal_texture = load("res://chars/%s/%s_normal.png" % [kind, part])
			mat.roughness = 0.85
			mi.set_surface_override_material(s, mat)
		if winter and LOOK.has(kind):
			_dress(mi)
	if winter and LOOK.has(kind) and LOOK[kind][1].a > 0:
		_hat(LOOK[kind][1])
	var old := m.find_children("*", "AnimationPlayer", true, false)
	for o in old:
		o.queue_free()
	ap = AnimationPlayer.new()
	m.add_child(ap)
	ap.root_node = ap.get_path_to(skel.get_parent())
	ap.add_animation_library("", _library())
	play("idle")
	ap.seek(randf() * 2.0, true)

func _bone_at(n: String) -> Vector3:
	var pre := skel.get_bone_name(0).get_slice(" ", 0) + " "
	var i := skel.find_bone(pre + n)
	return skel.get_bone_global_rest(i).origin if i >= 0 else Vector3.ZERO

## Голова и волосы — детские, всё ниже шеи — одежда донора, подогнанная по костям.
func _dress(mi: MeshInstance3D) -> void:
	if not _dressed.has(kind):
		_dressed[kind] = _tailor(mi)
	var d: Array = _dressed[kind]
	mi.mesh = d[0]
	mi.skin = d[1]
	for s in d[2].size():
		mi.set_surface_override_material(s, d[2][s])

## Для каждой кости донора: куда она переносится на нашем скелете.
func _bone_maps(donor: Skeleton3D) -> Array:
	var pre := skel.get_bone_name(0).get_slice(" ", 0)
	var dpre := donor.get_bone_name(0).get_slice(" ", 0)
	var girth := skel.get_bone_global_rest(0).origin.y / donor.get_bone_global_rest(0).origin.y
	var out: Array = []
	for i in donor.get_bone_count():
		var j := i
		var ti := -1
		while j >= 0:
			ti = skel.find_bone(donor.get_bone_name(j).replace(dpre, pre))
			if ti >= 0:
				break
			j = donor.get_bone_parent(j)
		ti = maxi(ti, 0)
		var src := donor.get_bone_global_rest(j if j >= 0 else 0)
		var dst := skel.get_bone_global_rest(ti)
		var along := girth
		# длина кости: до главного потомка (X — ось кости у Biped)
		for c in donor.get_bone_children(j):
			var cn := donor.get_bone_name(c).replace(dpre, pre)
			var tc := skel.find_bone(cn)
			var off := donor.get_bone_rest(c).origin
			if tc >= 0 and off.x > 0.06 and absf(off.x) > off.length() * 0.9:
				along = skel.get_bone_rest(tc).origin.length() / off.length()
				break
		var sc := Vector3(along, girth * 1.06, girth * 1.06)
		out.append([dst * Transform3D(Basis.from_scale(sc), Vector3.ZERO) * src.affine_inverse(), ti])
	return out

func _tailor(mi: MeshInstance3D) -> Array:
	var donor_name: String = LOOK[kind][0]
	var donor: Node3D = load("res://chars/%s/%s.fbx" % [donor_name, donor_name]).instantiate()
	var dsk: Skeleton3D = donor.find_children("*", "Skeleton3D", true, false)[0]
	var dmi: MeshInstance3D = donor.find_children("*", "MeshInstance3D", true, false)[0]
	var maps := _bone_maps(dsk)
	var out := ArrayMesh.new()
	var materials: Array = []
	for s in dmi.mesh.get_surface_count():
		if "body" in dmi.mesh.surface_get_material(s).resource_name.to_lower():
			out.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, _rebind(dmi, s, dsk, maps))
			var m := StandardMaterial3D.new()
			m.albedo_texture = load("res://chars/%s/body_color.png" % donor_name)
			m.normal_enabled = true
			m.normal_texture = load("res://chars/%s/body_normal.png" % donor_name)
			m.roughness = 0.85
			m.cull_mode = BaseMaterial3D.CULL_DISABLED
			materials.append(m)
	for s in mi.mesh.get_surface_count():
		var m: StandardMaterial3D = mi.get_surface_override_material(s)
		if not "body_color" in m.albedo_texture.resource_path:
			out.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, _rebind(mi, s, skel, []))
			materials.append(m)
	donor.free()
	var skin := Skin.new()
	for i in skel.get_bone_count():
		skin.add_bind(i, skel.get_bone_global_rest(i).affine_inverse())
	return [out, skin, materials]

## Переводит поверхность в пространство модели с индексами костей нашего скелета.
func _rebind(mi: MeshInstance3D, surface: int, sk: Skeleton3D, maps: Array) -> Array:
	var a: Array = mi.mesh.surface_get_arrays(surface)
	var verts: PackedVector3Array = a[Mesh.ARRAY_VERTEX]
	var norms: PackedVector3Array = a[Mesh.ARRAY_NORMAL]
	var tang: PackedFloat32Array = a[Mesh.ARRAY_TANGENT]
	var bones: PackedInt32Array = a[Mesh.ARRAY_BONES]
	var weights: PackedFloat32Array = a[Mesh.ARRAY_WEIGHTS]
	var per := bones.size() / verts.size()
	var ids: Array = []
	var binds: Array = []
	for b in mi.skin.get_bind_count():
		var n := str(mi.skin.get_bind_name(b))
		var bi := sk.find_bone(n) if n != "" else mi.skin.get_bind_bone(b)
		ids.append(bi)
		var t := sk.get_bone_global_rest(bi) * mi.skin.get_bind_pose(b)
		if maps.size():
			t = maps[bi][0] * t
		binds.append(t)
	var new_bones := PackedInt32Array()
	new_bones.resize(bones.size())
	for v in verts.size():
		var x := Vector3.ZERO
		var y := Vector3.ZERO
		var z := Vector3.ZERO
		var o := Vector3.ZERO
		for j in per:
			var k := v * per + j
			var w := weights[k]
			var bi: int = ids[bones[k]]
			new_bones[k] = maps[bi][1] if maps.size() else bi
			if w > 0.0:
				var t: Transform3D = binds[bones[k]]
				x += t.basis.x * w
				y += t.basis.y * w
				z += t.basis.z * w
				o += t.origin * w
		var blend := Basis(x, y, z)
		verts[v] = blend * verts[v] + o
		norms[v] = (blend * norms[v]).normalized()
		var tg := (blend * Vector3(tang[v * 4], tang[v * 4 + 1], tang[v * 4 + 2])).normalized()
		tang[v * 4] = tg.x
		tang[v * 4 + 1] = tg.y
		tang[v * 4 + 2] = tg.z
	var out := []
	out.resize(Mesh.ARRAY_MAX)
	out[Mesh.ARRAY_VERTEX] = verts
	out[Mesh.ARRAY_NORMAL] = norms
	out[Mesh.ARRAY_TANGENT] = tang
	out[Mesh.ARRAY_TEX_UV] = a[Mesh.ARRAY_TEX_UV]
	out[Mesh.ARRAY_INDEX] = a[Mesh.ARRAY_INDEX]
	if per == 8:   # оставляем 4 самые сильные кости
		var b4 := PackedInt32Array()
		var w4 := PackedFloat32Array()
		for v in verts.size():
			var order: Array = range(8)
			order.sort_custom(func(p, q): return weights[v * 8 + p] > weights[v * 8 + q])
			var sum := 0.0
			for j in 4:
				sum += weights[v * 8 + order[j]]
			for j in 4:
				b4.append(new_bones[v * 8 + order[j]])
				w4.append(weights[v * 8 + order[j]] / maxf(sum, 0.001))
		new_bones = b4
		weights = w4
	out[Mesh.ARRAY_BONES] = new_bones
	out[Mesh.ARRAY_WEIGHTS] = weights
	return out

func _hat(color: Color) -> void:
	var at := BoneAttachment3D.new()
	var head := skel.get_bone_name(0).get_slice(" ", 0) + " Head"
	at.bone_name = head
	skel.add_child(at)
	# кость головы смотрит осью X вверх
	var k := _bone_at("Head").y / 1.3
	var lift := 1.0 + (k - 1.0) * 1.1
	var sm := SphereMesh.new()
	sm.radius = 0.114
	sm.height = 0.114
	sm.is_hemisphere = true
	var cap := MeshInstance3D.new()
	cap.mesh = sm
	cap.material_override = World.flat(color, 1.0)
	cap.position = Vector3(0.093 * lift, 0.012, 0)
	cap.rotation.z = -PI / 2
	cap.scale = Vector3(1.08, 1.05, 0.98)
	at.add_child(cap)
	var pom := SphereMesh.new()
	pom.radius = 0.032
	pom.height = 0.064
	var p := MeshInstance3D.new()
	p.mesh = pom
	p.material_override = World.flat(color.lightened(0.4), 1.0)
	p.position = Vector3(0.093 * lift + 0.12, 0.012, 0)
	at.add_child(p)

func _library() -> AnimationLibrary:
	if _cache.has(kind):
		return _cache[kind]
	var lib := AnimationLibrary.new()
	var g := "f" if kind in ["girl1", "girl2", "woman"] else "m"
	var root := skel.get_bone_name(0)
	var prefix := root.get_slice(" ", 0)
	var path := str(skel.get_parent().get_path_to(skel))
	for n in ["idle", "walk", "run", "crouch", "wave"]:
		var src: Node = load("res://anim/%s_%s.fbx" % [g, n]).instantiate()
		var sap: AnimationPlayer = src.find_children("*", "AnimationPlayer", true, false)[0]
		var a: Animation = sap.get_animation(sap.get_animation_list()[0])
		var ssk: Skeleton3D = src.find_children("*", "Skeleton3D", true, false)[0]
		var ratio := skel.get_bone_rest(0).origin.y / ssk.get_bone_rest(0).origin.y
		var out := Animation.new()
		out.length = a.length
		out.loop_mode = Animation.LOOP_LINEAR
		for t in a.get_track_count():
			var tp := a.track_get_path(t)
			if tp.get_subname_count() == 0:
				continue
			var bone := str(tp.get_subname(0)).replace("Bip01", prefix)
			var bi := skel.find_bone(bone)
			var type := a.track_get_type(t)
			if bi < 0 or (type == Animation.TYPE_POSITION_3D and bi != 0) or type == Animation.TYPE_SCALE_3D:
				continue
			var nt := out.add_track(type)
			out.track_set_path(nt, "%s:%s" % [path, bone])
			for k in a.track_get_key_count(t):
				var v = a.track_get_key_value(t, k)
				if type == Animation.TYPE_POSITION_3D:
					var r := skel.get_bone_rest(0).origin
					v = Vector3(r.x, v.y * ratio, r.z)
				out.track_insert_key(nt, a.track_get_key_time(t, k), v)
		lib.add_animation(n, out)
		src.free()
	_cache[kind] = lib
	return lib

func play(n: String, sp := 1.0) -> void:
	if cur != n:
		cur = n
		ap.play(n, 0.25)
	ap.speed_scale = sp

func face(p: Vector3, w := 1.0) -> void:
	var d := p - global_position
	if Vector2(d.x, d.z).length() > 0.05:
		rotation.y = lerp_angle(rotation.y, atan2(d.x, d.z), w)
