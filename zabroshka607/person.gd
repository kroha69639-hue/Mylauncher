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

## Зимняя одежда: куртка, штаны, шапка.
const LOOK := {
	"boy1": [Color(0.09, 0.17, 0.33), Color(0.12, 0.13, 0.16), Color(0.55, 0.07, 0.06)],
	"boy2": [Color(0.5, 0.2, 0.04), Color(0.09, 0.09, 0.1), Color(0.07, 0.24, 0.16)],
	"girl1": [Color(0.42, 0.05, 0.14), Color(0.1, 0.12, 0.22), Color(0.8, 0.78, 0.72)],
	"girl2": [Color(0.08, 0.22, 0.17), Color(0.07, 0.07, 0.09), Color.TRANSPARENT],
	"man": [Color(0.13, 0.1, 0.07), Color(0.07, 0.07, 0.08), Color(0.22, 0.17, 0.12)],
}
const WINTER := """shader_type spatial;
uniform sampler2D tex : source_color, filter_linear_mipmap;
uniform sampler2D nrm : hint_normal, filter_linear_mipmap;
uniform vec3 jacket : source_color;
uniform vec3 pants : source_color;
void fragment() {
	vec3 t = texture(tex, UV).rgb;
	float l = clamp(dot(t, vec3(0.33)), 0.0, 0.6);
	vec3 c = t;
	if (COLOR.r > 0.8) c = vec3(0.025, 0.022, 0.02);
	else if (COLOR.r > 0.55) c = pants * (0.75 + l);
	else if (COLOR.r > 0.25) c = jacket * (0.85 + l * 0.5);
	ALBEDO = c;
	ROUGHNESS = 0.9;
	NORMAL_MAP = texture(nrm, UV).rgb;
}"""
static var _winter: Shader
static var _meshes := {}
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
	if winter and LOOK.has(kind) and LOOK[kind][2].a > 0:
		_hat(LOOK[kind][2])
	var old := m.find_children("*", "AnimationPlayer", true, false)
	for o in old:
		o.queue_free()
	ap = AnimationPlayer.new()
	m.add_child(ap)
	ap.root_node = ap.get_path_to(skel.get_parent())
	ap.add_animation_library("", _library())
	play("idle")
	ap.seek(randf() * 2.0, true)

func _dress(mi: MeshInstance3D) -> void:
	if _winter == null:
		_winter = Shader.new()
		_winter.code = WINTER
	var mats: Array = []
	for s in mi.mesh.get_surface_count():
		mats.append(mi.get_surface_override_material(s))
	var body := -1
	for s in mats.size():
		if "body_color" in mats[s].albedo_texture.resource_path:
			body = s
	if body < 0:
		return
	if not _meshes.has(kind):
		var out := ArrayMesh.new()
		for s in mi.mesh.get_surface_count():
			var a: Array = mi.mesh.surface_get_arrays(s)
			var flags: int = mi.mesh.surface_get_format(s) & Mesh.ARRAY_FLAG_USE_8_BONE_WEIGHTS
			if s == body:
				var verts: PackedVector3Array = a[Mesh.ARRAY_VERTEX]
				var norms: PackedVector3Array = a[Mesh.ARRAY_NORMAL]
				var bones: PackedInt32Array = a[Mesh.ARRAY_BONES]
				var weights: PackedFloat32Array = a[Mesh.ARRAY_WEIGHTS]
				var per := bones.size() / verts.size()
				var cols := PackedColorArray()
				cols.resize(verts.size())
				for v in verts.size():
					var best := 0
					for k in per:
						if weights[v * per + k] > weights[v * per + best]:
							best = k
					var bi := bones[v * per + best]
					var n := str(mi.skin.get_bind_name(bi))
					if n == "":
						n = skel.get_bone_name(mi.skin.get_bind_bone(bi))
					var zone := 0.0
					var puff := 0.0
					if "Foot" in n or "Toe" in n:
						zone = 1.0
						puff = 0.012
					elif "Pelvis" in n or "Thigh" in n or "Calf" in n:
						zone = 0.7
						puff = 0.008
					elif "Spine" in n or "Clavicle" in n or "UpperArm" in n or "Forearm" in n or "ForeTwist" in n or "UpArmTwist" in n or "Breast" in n:
						zone = 0.4
						puff = 0.018
					cols[v] = Color(zone, 0, 0)
					verts[v] += norms[v] * puff
				a[Mesh.ARRAY_VERTEX] = verts
				a[Mesh.ARRAY_COLOR] = cols
			out.add_surface_from_arrays(Mesh.PRIMITIVE_TRIANGLES, a, [], {}, flags)
			out.surface_set_material(s, mi.mesh.surface_get_material(s))
		_meshes[kind] = out
	mi.mesh = _meshes[kind]
	for s in mats.size():
		mi.set_surface_override_material(s, mats[s])
	var m := ShaderMaterial.new()
	m.shader = _winter
	m.set_shader_parameter("tex", mats[body].albedo_texture)
	m.set_shader_parameter("nrm", mats[body].normal_texture)
	m.set_shader_parameter("jacket", LOOK[kind][0])
	m.set_shader_parameter("pants", LOOK[kind][1])
	mi.set_surface_override_material(body, m)

func _hat(color: Color) -> void:
	var at := BoneAttachment3D.new()
	var head := skel.get_bone_name(0).get_slice(" ", 0) + " Head"
	at.bone_name = head
	skel.add_child(at)
	# кость головы смотрит осью X вверх
	var sm := SphereMesh.new()
	sm.radius = 0.114
	sm.height = 0.114
	sm.is_hemisphere = true
	var cap := MeshInstance3D.new()
	cap.mesh = sm
	cap.material_override = World.flat(color, 1.0)
	cap.position = Vector3(0.108, 0.012, 0)
	cap.rotation.z = -PI / 2
	cap.scale = Vector3(1.08, 1.05, 0.98)
	at.add_child(cap)
	var pom := SphereMesh.new()
	pom.radius = 0.032
	pom.height = 0.064
	var p := MeshInstance3D.new()
	p.mesh = pom
	p.material_override = World.flat(color.lightened(0.4), 1.0)
	p.position = Vector3(0.228, 0.012, 0)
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
