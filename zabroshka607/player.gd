class_name Player
extends CharacterBody3D
var cam: Camera3D
var light: SpotLight3D
var frozen := false
var hidden_in := {}
var sens := 0.0025
var stamina := 1.0
var bob := 0.0
var crouch := false
var battery := 1.0
var running := false
signal step

func _ready() -> void:
	var cs := CollisionShape3D.new()
	var sh := CapsuleShape3D.new()
	sh.radius = 0.28
	sh.height = 1.4
	cs.shape = sh
	cs.position.y = 0.72
	add_child(cs)
	floor_snap_length = 0.6
	cam = Camera3D.new()
	cam.position.y = 1.35
	cam.fov = 72
	cam.near = 0.05
	add_child(cam)
	cam.current = true
	light = SpotLight3D.new()
	light.position = Vector3(0.18, -0.15, 0)
	light.spot_range = 17
	light.spot_angle = 30
	light.spot_attenuation = 0.9
	light.light_color = Color(1.0, 0.93, 0.78)
	light.light_energy = 3.2
	light.shadow_enabled = true
	light.visible = false
	cam.add_child(light)

func _unhandled_input(e: InputEvent) -> void:
	if e is InputEventMouseMotion and Input.mouse_mode == Input.MOUSE_MODE_CAPTURED:
		rotation.y -= e.relative.x * sens
		cam.rotation.x = clampf(cam.rotation.x - e.relative.y * sens, -1.4, 1.4)

func _physics_process(dt: float) -> void:
	if light.visible:
		battery = maxf(0.0, battery - dt / 600.0)
		light.light_energy = 0.9 + 2.5 * minf(1.0, battery * 2.5)
		if battery < 0.12 and randf() < 0.04:
			light.light_energy = 0.2
	if frozen or not hidden_in.is_empty():
		velocity = Vector3.ZERO
		return
	var i := Vector2.ZERO
	i.x = int(Input.is_physical_key_pressed(KEY_D)) - int(Input.is_physical_key_pressed(KEY_A))
	i.y = int(Input.is_physical_key_pressed(KEY_S)) - int(Input.is_physical_key_pressed(KEY_W))
	crouch = Input.is_physical_key_pressed(KEY_C) or Input.is_physical_key_pressed(KEY_CTRL)
	running = Input.is_physical_key_pressed(KEY_SHIFT) and i != Vector2.ZERO and stamina > 0.05 and not crouch
	stamina = clampf(stamina + (-dt / 7.0 if running else dt / 9.0), 0, 1)
	var sp := 4.4 if running else (1.3 if crouch else 2.5)
	var d := transform.basis * Vector3(i.x, 0, i.y).normalized()
	velocity.x = d.x * sp
	velocity.z = d.z * sp
	velocity.y = 0 if is_on_floor() else velocity.y - 9.8 * dt
	move_and_slide()
	cam.position.y = lerpf(cam.position.y, 0.85 if crouch else 1.35, dt * 8)
	var moving := Vector2(velocity.x, velocity.z).length()
	if moving > 0.3:
		var old := bob
		bob += dt * moving * 2.4
		if floor(old / PI) != floor(bob / PI):
			step.emit()
	var on := moving > 0.3
	var run := running and on
	var amp_y := 0.085 if run else 0.022
	var amp_x := 0.055 if run else 0.012
	cam.h_offset = lerpf(cam.h_offset, cos(bob) * amp_x if on else 0.0, dt * 14)
	cam.v_offset = lerpf(cam.v_offset, (absf(sin(bob)) - 0.5) * amp_y if on else 0.0, dt * 14)
	cam.rotation.z = lerpf(cam.rotation.z, cos(bob) * (0.022 if run else 0.004) if on else 0.0, dt * 12)
	cam.fov = lerpf(cam.fov, 78.0 if run else 72.0, dt * 5)
