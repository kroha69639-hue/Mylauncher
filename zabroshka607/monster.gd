class_name Monster
extends Node3D
## «Воспитатель» — высокий тёмный человек с белыми глазами.
var body: Person
var world: World
var player: Player
var route: Array = []
var ri := 0
var way: Array = []
var chasing := false
var lost := 0.0
var think := 0.0
var active := true
var speed_mul := 1.0
signal caught
signal spotted

func _ready() -> void:
	body = Person.make("man", false)
	add_child(body)
	for mi in body.find_children("*", "MeshInstance3D", true, false):
		for s in mi.mesh.get_surface_count():
			var m: StandardMaterial3D = mi.get_surface_override_material(s)
			m.albedo_color = Color(0.5, 0.52, 0.55) if "head" in m.albedo_texture.resource_path else Color(0.07, 0.065, 0.08)
	body.scale = Vector3(1.12, 1.28, 1.12)
	var head := BoneAttachment3D.new()
	head.bone_name = body.skel.get_bone_name(0).get_slice(" ", 0) + " Head"
	body.skel.add_child(head)
	var eye := SphereMesh.new()
	eye.radius = 0.014
	eye.height = 0.028
	for z in [-0.033, 0.033]:
		var e := MeshInstance3D.new()
		e.mesh = eye
		e.material_override = World.flat(Color(1, 0.95, 0.85), 1, 6.0)
		e.position = Vector3(0.085, 0.105, z)
		head.add_child(e)

func sees() -> bool:
	if not player.hidden_in.is_empty():
		return false
	var d := player.global_position - global_position
	var dist := Vector2(d.x, d.z).length()
	var fwd := Vector3(sin(body.rotation.y), 0, cos(body.rotation.y))
	var far := 7.0 if player.crouch else (11.0 if player.light.visible else 8.0)
	var heard := player.running and dist < 9.0
	if not heard:
		if dist > far or (dist > 2.0 and fwd.dot(d.normalized()) < 0.35):
			return false
	var q := PhysicsRayQueryParameters3D.create(global_position + Vector3(0, 1.6, 0), player.global_position + Vector3(0, 0.8 if player.crouch else 1.3, 0))
	q.exclude = [player.get_rid()]
	return heard or get_world_3d().direct_space_state.intersect_ray(q).is_empty()

func _physics_process(dt: float) -> void:
	if not active or route.is_empty() or player.frozen:
		body.play("idle")
		return
	think -= dt
	var s := sees()
	if s:
		if not chasing:
			chasing = true
			spotted.emit()
		lost = 0.0
	elif chasing:
		lost += dt
		if lost > 4.0 or not player.hidden_in.is_empty() and lost > 1.0:
			chasing = false
			way = []
	if chasing and think <= 0:
		think = 0.4
		way = world.path(global_position, player.global_position)
		way.append(player.global_position)
	elif way.is_empty():
		ri = (ri + 1) % route.size()
		way = world.path(global_position, route[ri])
	var sp := (2.9 if chasing else 1.05) * speed_mul
	if not way.is_empty():
		var t: Vector3 = way[0]
		t.y = global_position.y
		if global_position.distance_to(t) < 0.25:
			way.pop_front()
		else:
			global_position = global_position.move_toward(t, sp * dt)
			body.face(t, dt * 8)
	body.play("run" if chasing else "walk", 0.8 if chasing else 0.75)
	if player.hidden_in.is_empty() and Vector2(global_position.x - player.global_position.x, global_position.z - player.global_position.z).length() < 0.9:
		caught.emit()
