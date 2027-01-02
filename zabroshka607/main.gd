extends Node
## ЗАБРОШКА 6:07 — Владивосток, 1997. Сюжет и интерфейс.
const SAVE := "user://save.cfg"
const NAMES := {"Д": ["Димка", Color(1, 0.72, 0.35)], "К": ["Катя", Color(1, 0.55, 0.75)], "Л": ["Лера", Color(0.6, 0.85, 1)], "Я": ["Я (Саша)", Color(0.75, 1, 0.65)], "М": ["???", Color(0.75, 0.6, 1)], "С": ["Дворник", Color(0.8, 0.8, 0.8)], "": ["", Color.WHITE]}
var level: World
var player: Player
var monster: Monster
var friends := {}
var env: Environment
var sun: DirectionalLight3D
var ui: CanvasLayer
var sub: RichTextLabel
var obj: Label
var hint: Label
var note_box: PanelContainer
var note_text: Label
var fade: ColorRect
var menu: Control
var pause_menu: Control
var bars: Label
var snow: CPUParticles3D
var sounds := {}
var chapter := 0
var playing := false
var target_id := ""
var beacon := ""
var stats := {}
var safe_pos := Vector3.ZERO
var code_entry := ""
var code_mode := false
var valve_seq: Array = []
var bot := OS.get_environment("BOT") != ""
var started := 0.0
var bot_shot := 0
var low := false
var far_lights: Array = []
var cull_t := 0.0
signal used(id: String)
signal advance
signal note_closed
signal code_done(ok: bool)

# ───────────────────────── запуск
func _ready() -> void:
	process_mode = Node.PROCESS_MODE_ALWAYS
	var we := WorldEnvironment.new()
	env = Environment.new()
	env.background_mode = Environment.BG_COLOR
	env.ambient_light_source = Environment.AMBIENT_SOURCE_COLOR
	env.tonemap_mode = Environment.TONE_MAPPER_FILMIC
	env.fog_enabled = true
	env.glow_enabled = true
	env.glow_intensity = 0.5
	we.environment = env
	add_child(we)
	sun = DirectionalLight3D.new()
	sun.rotation_degrees = Vector3(-38, 35, 0)
	sun.shadow_enabled = true
	sun.directional_shadow_max_distance = 60
	add_child(sun)
	for n in ["wind", "drone", "step_snow", "step", "creak", "slam", "heart", "sting", "whisper", "pickup", "music", "growl", "steam"]:
		var a := AudioStreamPlayer.new()
		var st: AudioStreamWAV = load("res://snd/%s.wav" % n)
		if n in ["wind", "drone"]:
			st.loop_mode = AudioStreamWAV.LOOP_FORWARD
			st.loop_end = st.data.size() / 2
		a.stream = st
		a.volume_db = -12 if n in ["wind", "drone", "step", "step_snow"] else -4
		add_child(a)
		sounds[n] = a
	_build_ui()
	var q := ConfigFile.new()
	if q.load("user://gfx.cfg") == OK:
		low = q.get_value("g", "low", false)
	_apply_quality()
	if bot:
		started = Time.get_ticks_msec()
		Engine.time_scale = float(OS.get_environment("SPEED")) if OS.get_environment("SPEED") != "" else 4.0
		start(int(OS.get_environment("BOT")) - 1)
	else:
		_show_menu()

func snd(n: String) -> void:
	sounds[n].play()

func _atmo(kind: String) -> void:
	var out := kind in ["night", "morning", "menu"]
	sun.visible = out
	sun.light_color = Color(0.55, 0.65, 0.95) if kind != "morning" else Color(1.0, 0.72, 0.55)
	sun.light_energy = 0.32 if kind != "morning" else 0.9
	env.background_color = {"night": Color(0.035, 0.05, 0.095), "morning": Color(0.55, 0.45, 0.5), "menu": Color(0.035, 0.05, 0.095)}.get(kind, Color.BLACK)
	env.ambient_light_color = {"night": Color(0.25, 0.32, 0.52), "morning": Color(0.65, 0.58, 0.62), "menu": Color(0.25, 0.32, 0.52), "cellar": Color(0.16, 0.14, 0.13)}.get(kind, Color(0.14, 0.17, 0.23))
	env.ambient_light_energy = 1.0
	if out:
		var sky_mat := ShaderMaterial.new()
		sky_mat.shader = load("res://sky.gdshader")
		if kind == "morning":
			sky_mat.set_shader_parameter("top", Color(0.25, 0.3, 0.5))
			sky_mat.set_shader_parameter("horizon", Color(0.95, 0.6, 0.45))
			sky_mat.set_shader_parameter("stars", 0.0)
		var sky := Sky.new()
		sky.sky_material = sky_mat
		env.sky = sky
		env.background_mode = Environment.BG_SKY
		env.fog_sky_affect = 0.15
	else:
		env.background_mode = Environment.BG_COLOR
	env.fog_light_color = {"night": Color(0.08, 0.1, 0.17), "morning": Color(0.6, 0.5, 0.52), "menu": Color(0.08, 0.1, 0.17), "cellar": Color(0.03, 0.02, 0.015)}.get(kind, Color(0.012, 0.016, 0.022))
	env.fog_density = {"night": 0.0075, "morning": 0.006, "menu": 0.0075, "cellar": 0.055}.get(kind, 0.035)
	sounds.wind.stop()
	sounds.drone.stop()
	sounds["wind" if out else "drone"].play()

# ───────────────────────── скорость
func _apply_quality() -> void:
	var vp := get_viewport()
	vp.msaa_3d = Viewport.MSAA_DISABLED
	vp.scaling_3d_scale = 0.7 if low else 1.0
	env.glow_enabled = not low
	sun.shadow_enabled = not low
	sun.directional_shadow_max_distance = 35
	sun.directional_shadow_mode = DirectionalLight3D.SHADOW_ORTHOGONAL
	if player:
		player.light.shadow_enabled = not low
		player.cam.far = 280 if low else 1500

func _toggle_quality(b: Button) -> void:
	low = not low
	b.text = "Графика: быстрая" if low else "Графика: красивая"
	var q := ConfigFile.new()
	q.set_value("g", "low", low)
	q.save("user://gfx.cfg")
	_apply_quality()

## Дальние фонари выключаются — это заметно разгружает видеокарту.
func _cache_lights() -> void:
	far_lights = level.find_children("*", "OmniLight3D", true, false)

func _cull_lights() -> void:
	var cam := get_viewport().get_camera_3d()
	if not cam:
		return
	var reach_m := 24.0 if low else 45.0
	for l in far_lights:
		if is_instance_valid(l):
			l.visible = l.global_position.distance_to(cam.global_position) < reach_m + l.omni_range

# ───────────────────────── интерфейс
func _lbl(parent: Node, size: int, anchor: int, color := Color.WHITE) -> Label:
	var l := Label.new()
	l.add_theme_font_size_override("font_size", size)
	l.add_theme_color_override("font_color", color)
	l.add_theme_color_override("font_outline_color", Color.BLACK)
	l.add_theme_constant_override("outline_size", 6)
	parent.add_child(l)
	l.set_anchors_and_offsets_preset(anchor, Control.PRESET_MODE_MINSIZE, 24)
	return l

func _build_ui() -> void:
	ui = CanvasLayer.new()
	add_child(ui)
	var dot := _lbl(ui, 20, Control.PRESET_CENTER, Color(1, 1, 1, 0.6))
	dot.text = "·"
	obj = _lbl(ui, 22, Control.PRESET_TOP_LEFT, Color(0.95, 0.9, 0.7))
	bars = _lbl(ui, 18, Control.PRESET_TOP_RIGHT, Color(0.8, 0.85, 0.9))
	bars.grow_horizontal = Control.GROW_DIRECTION_BEGIN
	hint = _lbl(ui, 24, Control.PRESET_CENTER)
	hint.grow_horizontal = Control.GROW_DIRECTION_BOTH
	hint.position.y += 50
	sub = RichTextLabel.new()
	sub.bbcode_enabled = true
	sub.fit_content = true
	sub.mouse_filter = Control.MOUSE_FILTER_IGNORE
	sub.add_theme_font_size_override("normal_font_size", 25)
	sub.add_theme_font_size_override("bold_font_size", 25)
	sub.add_theme_color_override("font_outline_color", Color.BLACK)
	sub.add_theme_constant_override("outline_size", 8)
	ui.add_child(sub)
	sub.anchor_left = 0.12
	sub.anchor_right = 0.88
	sub.anchor_top = 0.8
	sub.anchor_bottom = 0.98
	note_box = PanelContainer.new()
	var sb := StyleBoxFlat.new()
	sb.bg_color = Color(0.82, 0.77, 0.62)
	sb.set_content_margin_all(36)
	note_box.add_theme_stylebox_override("panel", sb)
	ui.add_child(note_box)
	note_box.anchor_left = 0.24
	note_box.anchor_right = 0.76
	note_box.anchor_top = 0.16
	note_box.anchor_bottom = 0.78
	note_text = Label.new()
	note_text.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	note_text.add_theme_font_size_override("font_size", 24)
	note_text.add_theme_color_override("font_color", Color(0.13, 0.1, 0.2))
	note_box.add_child(note_text)
	note_box.visible = false
	fade = ColorRect.new()
	fade.color = Color(0, 0, 0, 0)
	fade.mouse_filter = Control.MOUSE_FILTER_IGNORE
	ui.add_child(fade)
	fade.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	ui.move_child(fade, 0)      # затемнение под текстом, чтобы реплики были видны

func _button(parent: Node, text: String, f: Callable) -> Button:
	var b := Button.new()
	b.text = text
	b.custom_minimum_size = Vector2(320, 48)
	b.add_theme_font_size_override("font_size", 24)
	b.pressed.connect(f)
	parent.add_child(b)
	return b

func _quality_button(parent: Node) -> void:
	var b := _button(parent, "Графика: быстрая" if low else "Графика: красивая", func(): pass)
	b.pressed.connect(func(): _toggle_quality(b))

func _panel(title: String, subtitle: String, alpha: float) -> Array:
	var root := ColorRect.new()
	root.color = Color(0, 0, 0, alpha)
	ui.add_child(root)
	root.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	var v := VBoxContainer.new()
	v.add_theme_constant_override("separation", 14)
	root.add_child(v)
	v.position = Vector2(80, 100)
	for d in [[title, 68, Color(0.92, 0.95, 1)], [subtitle, 22, Color(0.7, 0.75, 0.85)]]:
		var l := Label.new()
		l.text = d[0]
		l.add_theme_font_size_override("font_size", d[1])
		l.add_theme_color_override("font_color", d[2])
		v.add_child(l)
	return [root, v]

func _show_menu() -> void:
	_clear()
	_atmo("menu")
	level = Town.new()
	add_child(level)
	level.build()
	level.finish()
	_cache_lights()
	var cam := Camera3D.new()
	level.add_child(cam)
	var ground := Vector3(0, level.height(Town.DORM.x, Town.DORM.z), 0)
	cam.position = level.on_ground(level.dw(Vector3(12, 0, 34)), 2.4)
	cam.look_at(level.dw(Vector3(-16, 7.0, 0)) + ground)
	cam.far = 1500
	cam.current = true
	_snow(cam)
	var p := _panel("ЗАБРОШКА 6:07", "Владивосток, бухта Тихая. 1 января 2027 года.", 0.35)
	menu = p[0]
	var cfg := ConfigFile.new()
	if cfg.load(SAVE) == OK:
		_button(p[1], "Продолжить", func(): start(cfg.get_value("s", "chapter", 0)))
	_button(p[1], "Новая игра", func(): start(0))
	_quality_button(p[1])
	_button(p[1], "Выход", func(): get_tree().quit())
	var help := Label.new()
	help.text = "\nWASD — идти    Shift — бежать    C — присесть    F — фонарик\nE — действие    Пробел — дальше    H — подсказка    M — карта\nEsc — пауза    F11 — весь экран\n\nКарта: © участники OpenStreetMap"
	help.add_theme_font_size_override("font_size", 18)
	p[1].add_child(help)
	Input.mouse_mode = Input.MOUSE_MODE_VISIBLE

func _pause(on: bool) -> void:
	get_tree().paused = on
	Input.mouse_mode = Input.MOUSE_MODE_VISIBLE if on else Input.MOUSE_MODE_CAPTURED
	if on:
		var p := _panel("Пауза", "Игра сохраняется в начале каждой главы.", 0.75)
		pause_menu = p[0]
		_button(p[1], "Продолжить", func(): _pause(false))
		_quality_button(p[1])
		_button(p[1], "Мышь медленнее", func(): player.sens *= 0.8)
		_button(p[1], "Мышь быстрее", func(): player.sens *= 1.25)
		_button(p[1], "В главное меню", func():
			get_tree().paused = false
			get_tree().reload_current_scene())
		_button(p[1], "Выход", func(): get_tree().quit())
	elif pause_menu:
		pause_menu.queue_free()
		pause_menu = null

func _snow(parent: Node3D) -> void:
	snow = CPUParticles3D.new()
	var q := QuadMesh.new()
	q.size = Vector2(0.025, 0.025)
	var m := StandardMaterial3D.new()
	m.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	m.billboard_mode = BaseMaterial3D.BILLBOARD_ENABLED
	m.albedo_color = Color(0.7, 0.75, 0.85)
	q.material = m
	snow.mesh = q
	snow.amount = 400 if low else 900
	snow.lifetime = 6
	snow.preprocess = 6
	snow.emission_shape = CPUParticles3D.EMISSION_SHAPE_BOX
	snow.emission_box_extents = Vector3(14, 1, 14)
	snow.direction = Vector3(0.3, -1, 0)
	snow.spread = 12
	snow.gravity = Vector3.ZERO
	snow.initial_velocity_min = 0.7
	snow.initial_velocity_max = 1.3
	snow.local_coords = false
	snow.position = Vector3(0, 5, 0)
	parent.add_child(snow)

# ───────────────────────── карта района (M)
var map_view: Control

func _toggle_map() -> void:
	if map_view:
		map_view.queue_free()
		map_view = null
		return
	if not level is Town:
		return
	map_view = ColorRect.new()
	map_view.color = Color(0.03, 0.05, 0.09, 0.93)
	ui.add_child(map_view)
	map_view.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	var canvas := Control.new()
	map_view.add_child(canvas)
	canvas.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	var t: Town = level
	canvas.draw.connect(func():
		var size := canvas.size
		var k := minf(size.x / 1100.0, size.y / 760.0)
		var mid := Vector2(-160, -80)
		var to := func(x: float, z: float) -> Vector2: return size / 2 + (Vector2(x, z) - mid) * k
		for bl in t.data.buildings:
			var pts := PackedVector2Array()
			for q in bl.p:
				pts.append(to.call(q[0], q[1]))
			if not Geometry2D.triangulate_polygon(pts).is_empty():
				canvas.draw_colored_polygon(pts, Color(0.25, 0.29, 0.38))
		var done := {}
		for r in t.data.roads:
			if r.w < 3.0:
				continue
			for i in range(1, r.p.size()):
				canvas.draw_line(to.call(r.p[i - 1][0], r.p[i - 1][1]), to.call(r.p[i][0], r.p[i][1]), Color(0.75, 0.75, 0.7) if r.n != "" else Color(0.45, 0.45, 0.45), maxf(1.0, r.w * k * 0.6))
		for r in t.data.roads:
			if r.n != "" and not done.has(r.n):
				var q: Array = r.p[r.p.size() / 2]
				var at: Vector2 = to.call(q[0], q[1])
				if Rect2(Vector2(20, 20), size - Vector2(220, 40)).has_point(at):
					done[r.n] = true
					canvas.draw_string(ThemeDB.fallback_font, at, r.n.replace("улица ", "ул. ").replace(" улица", " ул."), HORIZONTAL_ALIGNMENT_LEFT, -1, 15, Color(1, 0.9, 0.5))
		var d: Vector3 = Town.DORM
		canvas.draw_circle(to.call(d.x, d.z), 8, Color(1, 0.2, 0.2))
		canvas.draw_string(ThemeDB.fallback_font, to.call(d.x, d.z) + Vector2(12, 5), "общежитие", HORIZONTAL_ALIGNMENT_LEFT, -1, 18, Color(1, 0.5, 0.5))
		if t.things.has(beacon):
			var g: Vector3 = t.things[beacon].pos
			canvas.draw_arc(to.call(g.x, g.z), 11, 0, TAU, 24, Color(0.4, 1, 0.5), 3)
		canvas.draw_circle(to.call(player.position.x, player.position.z), 6, Color(0.4, 0.8, 1))
		canvas.draw_string(ThemeDB.fallback_font, Vector2(24, size.y - 20), "M — закрыть     © участники OpenStreetMap", HORIZONTAL_ALIGNMENT_LEFT, -1, 16))

# ───────────────────────── управление уровнями
func _clear() -> void:
	_hide_help()
	waiting = []
	if level:
		level.queue_free()
		remove_child(level)
	level = null
	if map_view:
		map_view.queue_free()
		map_view = null
	player = null
	monster = null
	friends = {}

func start(ch: int) -> void:
	if menu:
		menu.queue_free()
		menu = null
	playing = true
	chapter = ch
	if not bot:
		Input.mouse_mode = Input.MOUSE_MODE_CAPTURED
	[ch_yard, ch_floor1, ch_floor2, ch_cellar, ch_escape][ch].call()

func load_level(kind: String, at: Vector3, yaw: float) -> void:
	_clear()
	beacon = ""
	sub.text = ""
	obj.text = ""
	if kind in ["night", "morning"]:
		level = Town.new()
		add_child(level)
		level.build(kind == "morning")
		level.finish()
		_atmo(kind)
	else:
		level = School.new()
		add_child(level)
		level.build(kind)
		var keep: Array = level.doors.values()
		for a in level.lamps:
			keep.append(a[1])
		level.bake(keep, 8.0)
		_atmo(kind)
		if kind == "cellar":
			level.power(false)
	level.process_mode = Node.PROCESS_MODE_PAUSABLE
	_cache_lights()
	player = Player.new()
	level.add_child(player)
	player.cam.far = 280 if low else 1500
	player.light.shadow_enabled = not low
	at.y += level.height(at.x, at.z)
	player.position = at
	player.rotation.y = yaw
	safe_pos = at
	player.step.connect(func(): snd("step_snow" if level is Town else "step"))
	if level is Town:
		_snow(player)
	else:
		player.light.visible = true
	var cfg := ConfigFile.new()
	cfg.set_value("s", "chapter", chapter)
	cfg.save(SAVE)

func friend(k: String, at: Vector3, follow := true) -> void:
	var kind: String = {"Д": "boy2", "К": "girl1", "Л": "girl2"}[k]
	var p := Person.make(kind)
	level.add_child(p)
	p.position = at
	p.set_meta("follow", follow)
	p.set_meta("way", [])
	friends[k] = p

func spawn_monster(route: Array, mul := 1.0) -> void:
	monster = Monster.new()
	monster.world = level
	monster.player = player
	monster.route = route
	monster.speed_mul = mul
	monster.position = route[0]
	level.add_child(monster)
	monster.spotted.connect(func(): snd("sting"); snd("growl"))
	monster.caught.connect(_caught)

func _caught() -> void:
	if not monster or not monster.active:
		return
	var m := monster
	m.active = false
	player.frozen = true
	player.look_at(Vector3(m.position.x, player.position.y, m.position.z))
	player.cam.rotation.x = 0.28
	snd("sting")
	await sleep(0.9)
	await fade_to(1.0, 0.4)
	sub.text = "[center]«Отбой был в девять часов…»[/center]"
	await sleep(2.5)
	if not is_instance_valid(m):
		return
	m.position = m.route[0]
	m.chasing = false
	m.way = []
	player.position = safe_pos
	player.frozen = false
	m.active = true
	sub.text = ""
	await fade_to(0.0, 0.6)

func sleep(t: float) -> void:
	await get_tree().create_timer(t, false).timeout

func fade_to(a: float, t := 1.0) -> void:
	var tw := create_tween()
	tw.tween_property(fade, "color:a", a, t)
	await tw.finished

func card(text: String) -> void:
	fade.color.a = 1.0
	var l := _lbl(ui, 34, Control.PRESET_CENTER)
	l.text = text
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	l.set_anchors_and_offsets_preset(Control.PRESET_FULL_RECT)
	l.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	await sleep(4.0)
	l.queue_free()
	fade_to(0.0, 1.5)

func say(lines: Array) -> void:
	var lv := level
	for s in lines:
		if level != lv:
			return
		var who: Array = NAMES[s[0]]
		sub.text = "[center]%s%s[/center]" % ["[color=#%s][b]%s:[/b][/color] " % [who[1].to_html(false), who[0]] if who[0] != "" else "", s[1]]
		var done := [false]
		var f := func(): done[0] = true
		advance.connect(f)
		var left: float = 1.8 + s[1].length() * 0.06
		while left > 0 and not done[0] and level == lv:
			await get_tree().process_frame
			if not get_tree().paused:
				left -= get_process_delta_time() * (20.0 if bot else 1.0)
		advance.disconnect(f)
	if level == lv:
		sub.text = ""

func note(text: String) -> void:
	note_text.text = text + "\n\n                                   [ E — закрыть ]"
	note_box.visible = true
	player.frozen = true
	snd("pickup")
	if bot:
		_close_note.call_deferred()
	await note_closed

func _close_note() -> void:
	await sleep(0.2)
	if note_box.visible:
		note_box.visible = false
		player.frozen = false
		note_closed.emit()

## Поставить предмет, на который можно нажать E.
func item(id: String, at: Vector3, prompt: String, color: Color, size := Vector3(0.25, 0.18, 0.25), y := 0.6, radius := 2.0) -> void:
	var holder := Node3D.new()
	holder.position = at
	level.add_child(holder)
	level.box(Vector3(0, y, 0), size, World.flat(color, 0.4, 0.5), false, holder)
	level.omni(Vector3(0, y + 0.4, 0), color, 0.35, 1.8, holder)
	level.thing(id, at, prompt, holder, radius)

func spot(id: String, at: Vector3, prompt: String, radius := 2.2) -> void:
	level.thing(id, at, prompt, null, radius)

## Ждём, пока игрок не использует один из предметов.
# ───────────────────────── подсказки (H)
var waiting: Array = []      # что сейчас нужно найти
var help_box: Label
var trail: MultiMeshInstance3D
var trail_t := 0.0
const HELP := {
	"dima": "Димка ждёт у кирпичных гаражей во дворе, недалеко от того места, где ты вышел.",
	"katya": "Катя стоит у красных качелей, с другой стороны двора.",
	"lera": "Лера ждёт возле новогодней ёлки.",
	"kiosk": "Магазин «Каскад» на первом этаже дома. Подойди к светящемуся окну и нажми E.",
	"stop": "Остановка «Борисенко, 104» стоит у дороги. Названия улиц видны справа сверху.",
	"_reach": "Просто дойди до отмеченного места. Shift — бежать.",
	"yardman": "Подойди к человеку на дороге и нажми E.",
	"window": "Низкое окно справа от заколоченной двери общежития.",
	"crate": "Ящик лежит снаружи, за обрушенным углом здания (слева от двери).",
	"put": "Вернись к низкому окну и поставь ящик под него.",
	"climb": "Нажми E у окна, чтобы залезть.",
	"maindoor": "Главная дверь на южной стороне, в середине этажа.",
	"album": "Кладовая в левом верхнем углу этажа. Там альбом на полу.",
	"fuse1": "Пробки лежат в комнатах первого этажа. Заглядывай в каждую.",
	"fuse2": "Пробки лежат в комнатах первого этажа. Заглядывай в каждую.",
	"fuse3": "Пробки лежат в комнатах первого этажа. Заглядывай в каждую.",
	"panel": "Щиток висит на стене в коридоре.",
	"piano": "Актовый зал слева внизу. Иди на звук пианино.",
	"stairs": "Лестница в комнате справа внизу.",
	"lock": "Кабинет директора в правом конце этажа, на двери кодовый замок.",
	"code": "Код — это время, когда встали часы. Все выходили тоже в это время: 0607.",
	"key": "Связка ключей лежит в кабинете директора.",
	"down": "Возвращайся к лестнице, по которой поднялся.",
	"p1": "Записи лежат в классах и спальнях. Если идёт Воспитатель — прячься в шкафчик (E).",
	"p2": "Записи лежат в классах и спальнях. Если идёт Воспитатель — прячься в шкафчик (E).",
	"p3": "Записи лежат в классах и спальнях. Если идёт Воспитатель — прячься в шкафчик (E).",
	"p4": "Записи лежат в классах и спальнях. Если идёт Воспитатель — прячься в шкафчик (E).",
	"p5": "Записи лежат в классах и спальнях. Если идёт Воспитатель — прячься в шкафчик (E).",
	"bear": "Вещи Миши лежат на полу в разных углах подвала. C — красться, тогда он тебя хуже слышит.",
	"car": "Вещи Миши лежат на полу в разных углах подвала. C — красться, тогда он тебя хуже слышит.",
	"mitten": "Вещи Миши лежат на полу в разных углах подвала. C — красться, тогда он тебя хуже слышит.",
	"card": "Вещи Миши лежат на полу в разных углах подвала. C — красться, тогда он тебя хуже слышит.",
	"vr": "Краны по порядку: красный, синий, жёлтый. Сначала найди красный.",
	"vb": "Краны по порядку: красный, синий, жёлтый. Теперь нужен синий.",
	"vy": "Краны по порядку: красный, синий, жёлтый. Остался жёлтый.",
	"girls": "Катя и Лера в котельной.",
	"up": "Беги к лестнице, по которой спустился. Shift — бежать.",
	"unlock": "Главная дверь на первом этаже. Ключи у тебя.",
}

func _help_target() -> String:
	var best := ""
	var dist := 1e9
	for id in waiting:
		if level and level.things.has(id):
			if id in ["vr", "vb", "vy"]:
				return id
			var d: float = player.position.distance_to(level.things[id].pos)
			if d < dist:
				dist = d
				best = id
	return best

func _toggle_help() -> void:
	if help_box and help_box.visible:
		_hide_help()
		return
	if help_box == null:
		help_box = _lbl(ui, 22, Control.PRESET_TOP_LEFT, Color(0.75, 1.0, 0.8))
		help_box.position = Vector2(24, 84)
		help_box.custom_minimum_size.x = 620
		help_box.autowrap_mode = TextServer.AUTOWRAP_WORD_SMART
	var id := _help_target()
	var text: String = HELP.get(id, "Сейчас просто слушай, что говорят. Пробел — дальше.")
	if code_mode:
		text = HELP.code
	help_box.text = "ПОДСКАЗКА\n" + text + "\n\nE — действие · F — фонарик · Shift — бежать · C — красться" + ("\nM — карта района" if level is Town else "") + "\nH — убрать подсказку"
	help_box.visible = true
	trail_t = 25.0
	_draw_trail()

func _hide_help() -> void:
	if help_box:
		help_box.visible = false
	if is_instance_valid(trail):
		trail.queue_free()
	trail = null
	trail_t = 0.0

## Зелёные стрелки на земле от игрока к цели.
func _draw_trail() -> void:
	if is_instance_valid(trail):
		trail.queue_free()
	trail = null
	var id := _help_target()
	if id == "":
		return
	var goal_at: Vector3 = level.things[id].pos
	var way: Array = level.path(player.position, goal_at)
	var xf: Array = []
	var carry := 1.2
	for i in range(1, way.size()):
		var a: Vector3 = way[i - 1]
		var b: Vector3 = way[i]
		var len := a.distance_to(b)
		if len < 0.01:
			continue
		var d := (b - a) / len
		while carry < len and xf.size() < 60:
			var p := a + d * carry
			xf.append(Transform3D(Basis(Vector3.UP, atan2(d.x, d.z)) * Basis(Vector3.RIGHT, PI / 2), Vector3(p.x, level.height(p.x, p.z) + 0.2, p.z)))
			carry += 1.6
		carry -= len
	if xf.is_empty():
		return
	var arrow := PrismMesh.new()
	arrow.size = Vector3(0.32, 0.4, 0.02)
	var mm := MultiMesh.new()
	mm.transform_format = MultiMesh.TRANSFORM_3D
	mm.mesh = arrow
	mm.instance_count = xf.size()
	for i in xf.size():
		mm.set_instance_transform(i, xf[i])
	trail = MultiMeshInstance3D.new()
	trail.multimesh = mm
	var mat_ := StandardMaterial3D.new()
	mat_.albedo_color = Color(0.3, 1.0, 0.5)
	mat_.shading_mode = BaseMaterial3D.SHADING_MODE_UNSHADED
	mat_.cull_mode = BaseMaterial3D.CULL_DISABLED
	trail.material_override = mat_
	level.add_child(trail)

func wait_any(ids: Array, text: String) -> String:
	_hide_help()
	waiting = ids
	obj.text = "▶ " + text + "   [H — подсказка]"
	beacon = ids[0]
	stats[chapter] = stats.get(chapter, 0) + 1
	var lv := level
	if bot:
		_bot_go(ids[0])
	while true:
		var id: String = await used
		if level == lv and id in ids:
			beacon = ""
			waiting = []
			_hide_help()
			return id
	return ""

func goal(id: String, text: String) -> void:
	await wait_any([id], text)

## Собрать все предметы в любом порядке.
func collect(ids: Array, text: String, each: Callable) -> void:
	var left := ids.duplicate()
	var n := 0
	while not left.is_empty():
		var id := await wait_any(left, "%s (%d/%d)" % [text, n, ids.size()])
		left.erase(id)
		n += 1
		level.take(id)
		snd("pickup")
		await each.call(id, n)
	obj.text = ""

## Добежать до точки.
func reach(at: Vector3, text: String, r := 3.0) -> void:
	_hide_help()
	waiting = ["_reach"]
	obj.text = "▶ " + text + "   [H — подсказка]"
	level.thing("_reach", at, "", null, r)
	beacon = "_reach"
	var lv := level
	if bot:
		_bot_go("_reach")
	while level == lv and player.position.distance_to(at) > r:
		await get_tree().process_frame
	if level == lv:
		level.things.erase("_reach")
		beacon = ""
		waiting = []
		_hide_help()

func _bot_go(id: String) -> void:
	var lv := level
	await sleep(0.3)
	while player.frozen or not player.hidden_in.is_empty():
		await get_tree().process_frame
	if level != lv or not level.things.has(id):
		return
	var at: Vector3 = level.things[id].pos
	var way := level.path(player.position, at)
	var end: Vector3 = way[-1] if way.size() else at
	if Vector2(end.x - at.x, end.z - at.z).length() > maxf(level.things[id].radius, 2.2):
		print("BOT UNREACHABLE ", id, " chapter ", chapter, " ", end, " -> ", at)
		get_tree().quit(1)
	var dist := 0.0
	var prev := player.position
	for p in way:
		dist += Vector2(p.x - prev.x, p.z - prev.z).length()
		prev = p
	stats["walk"] = stats.get("walk", 0.0) + dist
	var gy: float = level.height(end.x, end.z) + 0.05
	player.position = Vector3(end.x, gy, end.z)
	player.look_at(Vector3(at.x, gy, at.z) + Vector3(0.001, 0, 0))
	for k in friends:
		var fp: Vector3 = player.position + player.basis.z * -1.8 + player.basis.x * (friends.keys().find(k) - 1) * 0.8
		if level is Town:
			fp.y = level.height(fp.x, fp.z)
		friends[k].position = fp
	print("BOT ch", chapter, " ", id, " ", obj.text)
	await sleep(0.6)
	if OS.get_environment("SHOTS") != "":
		await RenderingServer.frame_post_draw
		bot_shot += 1
		get_viewport().get_texture().get_image().save_png("/tmp/shots/%02d_%d_%s.png" % [bot_shot, chapter, id])
	if id != "_reach" and level == lv:
		used.emit(id)

# ───────────────────────── кадр
func _process(_dt: float) -> void:
	cull_t -= _dt
	if cull_t <= 0.0 and level:
		cull_t = 0.3
		_cull_lights()
	if not playing or not player or get_tree().paused:
		return
	for k in friends:
		_follow(friends[k], k, _dt)
	if trail_t > 0.0:      # стрелки обновляются, пока подсказка на экране
		var before := trail_t
		trail_t -= _dt
		if trail_t <= 0.0:
			_hide_help()
		elif int(before) != int(trail_t):
			_draw_trail()
	target_id = ""
	var best := 99.0
	var look := -player.cam.global_basis.z
	for id in level.things:
		var t: Dictionary = level.things[id]
		if t.prompt == "":
			continue
		var d: Vector3 = t.pos - player.position
		d.y = 0
		if d.length() < t.radius and d.length() < best and (d.length() < 1.0 or Vector3(look.x, 0, look.z).normalized().dot(d.normalized()) > 0.4):
			best = d.length()
			target_id = id
	hint.text = ""
	if not player.hidden_in.is_empty():
		hint.text = "E — вылезти из шкафчика"
	elif target_id != "":
		hint.text = "E — " + level.things[target_id].prompt
	elif level is School and _locker() >= 0:
		hint.text = "E — спрятаться"
	if code_mode:
		hint.text = "Код замка: %s\n(набери цифры, Esc — отойти)" % (code_entry + "____".substr(code_entry.length()))
	var b := "Фонарик %d%%" % int(player.battery * 100)
	if player.stamina < 0.98:
		b += "\nСилы %d%%" % int(player.stamina * 100)
	if level is Town:
		var here: String = level.street_at(player.position)
		if here != "":
			b += "\n" + here
	if (level is Town or Input.is_physical_key_pressed(KEY_TAB)) and level.things.has(beacon):
		var d: Vector3 = player.to_local(level.things[beacon].pos)
		var a := atan2(d.x, -d.z)
		b += "\nЦель: %s, %d м" % ["впереди" if absf(a) < 0.5 else ("сзади" if absf(a) > 2.4 else ("справа" if a > 0 else "слева")), int(Vector2(d.x, d.z).length())]
	bars.text = b
	if monster and monster.active:
		var dist := monster.position.distance_to(player.position)
		if (monster.chasing or dist < 7.0) and not sounds.heart.playing:
			snd("heart")

func _follow(p: Person, _k: String, dt: float) -> void:
	if not p.get_meta("follow"):
		p.play("idle")
		return
	var i := friends.keys().find(_k)
	var d := p.position.distance_to(player.position)
	if d > 14.0:
		p.position = player.position + player.basis.z * (1.5 + i * 0.7)
		p.position.y = level.height(p.position.x, p.position.z) if level is Town else player.position.y
		p.set_meta("way", [])
	var way: Array = p.get_meta("way")
	if d > 2.2 + i * 0.8 and (way.is_empty() or randf() < 0.03):
		way = level.path(p.position, player.position)
		p.set_meta("way", way)
	if d < 1.8 + i * 0.6:
		way.clear()
	if way.size():
		var t: Vector3 = way[0]
		t.y = p.position.y
		if p.position.distance_to(t) < 0.3:
			way.pop_front()
		else:
			var fast := d > 5.0
			for other in friends.values():
				var off: Vector3 = p.position - other.position
				if other != p and off.length() < 0.7 and off.length() > 0.01:
					p.position += off.normalized() * dt
			p.position = p.position.move_toward(t, (4.2 if fast else 2.4) * dt)
			p.position.y = level.height(p.position.x, p.position.z)
			p.face(t, dt * 8)
			p.play("run" if fast else "walk", 1.0 if fast else 1.15)
			return
	p.play("idle")
	p.face(player.position, dt * 3)

func _locker() -> int:
	for i in level.lockers.size():
		var l: Dictionary = level.lockers[i]
		if player.position.distance_to(l.pos + l.face * 0.8) < 1.1:
			return i
	return -1

func _interact() -> void:
	if not player.hidden_in.is_empty():
		player.position = player.hidden_in.pos + player.hidden_in.face * 0.95
		player.hidden_in = {}
		snd("creak")
	elif target_id != "":
		used.emit(target_id)
	elif level is School and _locker() >= 0 and not player.frozen:
		var l: Dictionary = level.lockers[_locker()]
		player.hidden_in = l
		player.position = l.pos + Vector3(0, 0.02, 0)
		player.rotation.y = atan2(-l.face.x, -l.face.z)
		player.cam.rotation.x = 0
		player.cam.position.y = 1.4
		snd("creak")

func _unhandled_input(e: InputEvent) -> void:
	if not (e is InputEventKey and e.pressed and not e.echo):
		return
	var k: int = e.physical_keycode
	if k == KEY_F11:
		var full := DisplayServer.window_get_mode() == DisplayServer.WINDOW_MODE_FULLSCREEN
		DisplayServer.window_set_mode(DisplayServer.WINDOW_MODE_WINDOWED if full else DisplayServer.WINDOW_MODE_FULLSCREEN)
	if not playing or not player:
		return
	if k == KEY_H and not get_tree().paused and not note_box.visible:
		_toggle_help()
		return
	if code_mode:
		if k == KEY_ESCAPE:
			code_mode = false
			player.frozen = false
			code_done.emit(false)
		var digit := -1
		if k >= KEY_0 and k <= KEY_9:
			digit = k - KEY_0
		elif k >= KEY_KP_0 and k <= KEY_KP_9:
			digit = k - KEY_KP_0
		if digit >= 0:
			code_entry += str(digit)
			snd("step")
			if code_entry.length() == 4:
				if code_entry == "0607":
					code_mode = false
					player.frozen = false
					code_done.emit(true)
				else:
					snd("slam")
					code_entry = ""
		return
	if k == KEY_ESCAPE:
		_pause(not get_tree().paused)
		return
	if get_tree().paused:
		return
	if note_box.visible:
		if k in [KEY_E, KEY_SPACE]:
			_close_note.call_deferred()
		return
	match k:
		KEY_E: _interact()
		KEY_M: _toggle_map()
		KEY_SPACE: advance.emit()
		KEY_F:
			player.light.visible = not player.light.visible
			snd("step")

# ═════════════════════════ СЮЖЕТ ═════════════════════════
func ch_yard() -> void:
	load_level("night", Town.START + Vector3(0, 0.1, 0), -2.2)
	var t: Town = level
	var sp: Dictionary = t.spots
	var lv := level
	friend("Д", sp["dima"], false)
	friend("К", sp["katya"], false)
	friend("Л", sp["lera"], false)
	card("1 января 2027 года.\nВладивосток, бухта Тихая.\n6:07 утра.\n\nВзрослые только что легли спать.")
	await sleep(3.0)
	await say([["Я", "Тихо закрыл дверь… Мама даже не проснулась."], ["Я", "Договаривались: все выходим в шесть ноль семь. Димка должен ждать у гаражей."]])
	spot("dima", friends["Д"].position, "поговорить с Димкой")
	await goal("dima", "Найди Димку у гаражей")
	level.take("dima")
	await say([["Д", "Санёк! С Новым годом! Я думал, ты проспишь."], ["Я", "Сам не проспи. Фонарики взял?"], ["Д", "Два папиных. Только батарейки сели. В магазине на мелочь хватит."], ["Д", "Пошли за девчонками. Катька у качелей мёрзнет."]])
	friends["Д"].set_meta("follow", true)
	spot("katya", friends["К"].position, "поговорить с Катей")
	await goal("katya", "Найди Катю у качелей")
	level.take("katya")
	await say([["К", "Наконец-то! Я уже пальцев не чувствую."], ["К", "Вы точно хотите в ту общагу в конце Тихой? Бабушка говорит, там раньше был интернат. Её не просто так бросили."], ["Д", "Бабушка твоя говорит, что и от телевизора слепнут."], ["К", "В восемьдесят седьмом там что-то случилось ночью. Всех детей увезли. Не всех."]])
	friends["К"].set_meta("follow", true)
	spot("lera", friends["Л"].position, "поговорить с Лерой")
	await goal("lera", "Лера ждёт у ёлки")
	level.take("lera")
	await say([["Л", "Смотрите, что я нашла у деда. Старый значок: «Интернат № 7»."], ["Я", "Твой дед там работал?"], ["Л", "Сторожем. Он не любит про это говорить. Только однажды сказал: «Часы там всегда стоят»."], ["Д", "Жуть. Всё, берём батарейки и вперёд. «Каскад» дальше по улице."]])
	friends["Л"].set_meta("follow", true)
	spot("kiosk", sp["kiosk"], "купить батарейки", 2.6)
	await goal("kiosk", "Купите батарейки в «Каскаде» (H — подсказка, M — карта)")
	level.take("kiosk")
	snd("pickup")
	player.light.visible = true
	await say([["", "Сонная продавщица молча кладёт на прилавок четыре батарейки и жвачку."], ["Я", "Есть свет! (F — включить и выключить фонарик)"], ["Д", "Гляди, японка стоит, правый руль. Батя такую с Зелёного угла пригнал."]])
	spot("stop", sp["stop"], "передохнуть на остановке", 2.6)
	await goal("stop", "Идите к остановке «Борисенко, 104»")
	level.take("stop")
	await say([["К", "С той горки бухту видно. На одном корабле гирлянды."], ["Л", "Папа в рейсе. Обещал вернуться к Рождеству."], ["Д", "А я хочу новую приставку."], ["Я", "Тебе же телефон подарили. Вчера."], ["Д", "Не порть праздник!"]])
	await reach(sp["walk"], "Идите дальше к общежитию", 6.0)
	var yard := Person.make("man")
	level.add_child(yard)
	yard.position = sp["yardman"]
	yard.face(sp["walk"])
	spot("yardman", yard.position, "подойти к дворнику")
	await goal("yardman", "Там кто-то стоит…")
	level.take("yardman")
	await say([["С", "Куда в такую рань, шпана?"], ["Я", "Гуляем. С Новым годом!"], ["С", "Гуляют они… К седьмой общаге не суйтесь."], ["С", "Там по утрам в окне свет. А последние жильцы съехали ещё в двадцать третьем."], ["К", "…Может, домой?"], ["Д", "Он специально пугает. Идём."]])
	await reach(sp["gate"], "Найдите дыру в заборе со стороны улицы Борисенко", 3.5)
	await say([["Д", "Вот она. Целый угол обвалился…"], ["Л", "Главные двери заколочены и на цепи."], ["Я", "Значит, ищем окно."]])
	spot("window", sp["window"], "осмотреть низкое окно", 2.4)
	await goal("window", "Найдите вход: осмотрите окно правее двери")
	level.take("window")
	await say([["Я", "Стекла нет. Но высоко — не залезть."], ["К", "Нужно что-нибудь подставить. За обрушенным углом был какой-то хлам."]])
	var crate := t.make_crate(sp["crate"])
	level.thing("crate", crate.position, "взять ящик", crate)
	await goal("crate", "Найдите ящик за обрушенным углом")
	level.take("crate")
	snd("creak")
	await say([["Д", "Тяжёлый! Взяли вдвоём."], ["", "В окне второго этажа на миг загорается огонёк. Никто, кроме тебя, этого не видит."]])
	spot("put", sp["window"], "поставить ящик под окно", 2.4)
	await goal("put", "Отнесите ящик к окну")
	level.take("put")
	t.make_crate(sp["sill"])
	snd("slam")
	spot("climb", sp["window"], "залезть в окно", 2.4)
	await goal("climb", "Лезьте внутрь")
	await say([["Я", "Я первый. Посвети мне."]])
	if level != lv:
		return
	await fade_to(1.0, 1.2)
	chapter = 1
	ch_floor1()

func ch_floor1() -> void:
	var s: School
	var tmp := School.new()
	tmp.plan = School.PLANS.floor1
	load_level("floor1", tmp.pos(21, 5), PI / 2)
	tmp.free()
	s = level
	var lv := level
	for k in ["Д", "К", "Л"]:
		friend(k, player.position + Vector3(0.3 * friends.size(), 0, 0.4 * friends.size() - 0.4))
	card("Глава 2\nПервый этаж")
	await sleep(4.0)
	snd("slam")
	await say([["", "За спиной с грохотом падает доска. Окно захлопнуло ставней."], ["К", "Оно само! Саша, оно само!"], ["Я", "Ветер. Наверное… Изнутри не открыть."], ["Д", "Значит, выйдем через главный вход. Он где-то посередине."]])
	spot("maindoor", s.pos(11.5, 10.6), "осмотреть главную дверь")
	await goal("maindoor", "Найдите главный выход (в холле, к югу)")
	level.take("maindoor")
	await say([["Д", "Цепь толщиной с мою руку. И замок."], ["Л", "Дед говорил, у директора были все ключи. Кабинет на втором этаже."], ["К", "На лестнице темно и половина ступенек провалена. Без света не пойду."], ["Я", "Вон щиток. Не хватает трёх пробок. Поищем в комнатах."]])
	item("fuse1", s.spots["2"], "взять пробку", Color(0.9, 0.75, 0.3))
	item("fuse2", s.spots["3"], "взять пробку", Color(0.9, 0.75, 0.3))
	item("fuse3", s.spots["4"], "взять пробку", Color(0.9, 0.75, 0.3))
	item("album", s.pos(2, 2), "посмотреть альбом", Color(0.6, 0.3, 0.3), Vector3(0.4, 0.06, 0.3))
	await goal("album", "Загляните в кладовую слева сверху")
	level.take("album")
	await note("ФОТОАЛЬБОМ. «4 «А» класс, декабрь 1986 года».\n\nДвадцать три ребёнка и высокий мужчина в чёрном. Под ним подпись: «Воспитатель Г. П. Морозов».\n\nОдин мальчик с краю обведён карандашом. Рядом: «МИША. Всегда ждёт в 6:07».")
	await say([["Л", "Часы на стене фотографии… тоже шесть ноль семь."]])
	await collect(["fuse1", "fuse2", "fuse3"], "Найдите пробки для щитка", func(_id, n):
		if n == 1:
			await say([["Д", "Одна есть. Фарфоровая, как у бабки на даче."]])
		elif n == 2:
			snd("whisper")
			await say([["М", "…вы пришли поиграть?.."], ["К", "Кто это сказал?! Димка, не смешно!"], ["Д", "Это не я!"]]))
	item("panel", s.pos(6.5, 5), "вставить пробки в щиток", Color(0.3, 0.9, 0.4), Vector3(0.6, 0.8, 0.2), 1.3)
	await goal("panel", "Вставьте пробки в щиток в коридоре")
	level.take("panel")
	snd("slam")
	s.power(true)
	await say([["Д", "Есть свет!"], ["", "Где-то в глубине здания само начинает играть пианино."]])
	snd("music")
	spot("piano", s.spots["p"] + Vector3(1, 0, 1.2), "подойти к пианино", 2.4)
	await goal("piano", "Проверьте, кто играет (актовый зал слева внизу)")
	level.take("piano")
	await say([["", "За пианино никого. Клавиши ещё качаются."], ["Л", "Эту песню мне дед напевал…"]])
	s.power(false)
	snd("sting")
	await sleep(1.2)
	s.power(true)
	friends["Л"].queue_free()
	friends.erase("Л")
	await say([["К", "Лера?.. ЛЕРА!"], ["Д", "Она только что тут стояла!"], ["М", "…она пошла наверх… ко мне…"], ["Я", "Идём наверх. Все вместе. Не отходить!"]])
	spot("stairs", s.spots["F"], "подняться по лестнице", 2.4)
	await goal("stairs", "Лестница на второй этаж (комната справа внизу)")
	if level != lv:
		return
	await fade_to(1.0, 1.0)
	chapter = 2
	ch_floor2()

func ch_floor2() -> void:
	var tmp := School.new()
	tmp.plan = School.PLANS.floor2
	load_level("floor2", tmp.pos(2, 6), -PI / 2)
	tmp.free()
	var s: School = level
	var lv := level
	friend("Д", player.position + Vector3(-1, 0, 0.5))
	friend("К", player.position + Vector3(-1, 0, -0.5))
	s.power(true)
	card("Глава 3\nСпальни и классы")
	await sleep(4.0)
	await say([["К", "Здесь теплее. Почему здесь теплее?"], ["Я", "Кабинет директора в правом конце. На двери кодовый замок."]])
	spot("lock", s.spots["C"] + Vector3(0, 0, 1.6), "осмотреть замок", 2.0)
	await goal("lock", "Найдите кабинет директора")
	level.take("lock")
	await say([["Д", "Четыре цифры. Может, где-то записано? Обыщем классы и спальни."]])
	var pages := {
		"p1": ["1", "ЖУРНАЛ ВОСПИТАТЕЛЯ. 3 декабря.\n\nДети не спят. Говорят, что Миша рассказывает им сказки после отбоя. Миша наказан. Снова."],
		"p2": ["2", "ПИСЬМО (не отправлено).\n\n«Мама, забери меня. Григорий Петрович запирает нас в подвале, если мы шепчемся. Там темно и шипят трубы. Я жду тебя каждое утро у окна. Миша»."],
		"p3": ["3", "РИСУНОК.\n\nВысокий чёрный человек с белыми глазами. Под кроватями — дети. Внизу крупно: «ЕСЛИ ОН ИДЁТ — ПРЯЧЬСЯ В ШКАФ И МОЛЧИ»."],
		"p4": ["4", "ОБЪЯСНИТЕЛЬНАЯ сторожа Н. Климова. 1 января 1987 г.\n\n«В котельной прорвало трубу. Воспитатель спустился за мальчиком и не вернулся. Все часы в здании встали в одно и то же время — в то, когда я услышал крик»."],
		"p5": ["5", "ЗАПИСКА ДИРЕКТОРА.\n\n«Код на мою дверь я сменил. Чтобы не забыть — это время, когда встали часы. Четыре цифры»."],
	}
	for id in pages:
		item(id, s.spots[pages[id][0]], "прочитать", Color(0.9, 0.88, 0.7), Vector3(0.3, 0.02, 0.4), 0.85)
	await collect(pages.keys(), "Соберите записи", func(id, n):
		await note(pages[id][1])
		if n == 2:
			snd("creak")
			await say([["К", "Вы слышали? Шаги. Тяжёлые."]])
			spawn_monster([s.pos(21, 6), s.pos(2, 6), s.pos(12, 6), s.pos(12, 9), s.pos(12, 6), s.pos(4, 6), s.pos(4, 2), s.pos(4, 6)], 0.9)
			await say([["Д", "Там ОН! С картинки!"], ["Я", "В шкафчики! (подойди к шкафчику и нажми E; C — красться)"]])
		elif n == 4:
			await say([["Л", "(издалека) Саша… тут темно… трубы шипят…"], ["Я", "Лера внизу. В котельной!"]]))
	await say([["Я", "Время, когда встали часы… Мы же видели его на фотографии."]])
	while level == lv:
		spot("code", s.spots["C"] + Vector3(0, 0, 1.6), "ввести код", 2.0)
		await goal("code", "Откройте кабинет директора")
		if bot:
			break
		code_entry = ""
		code_mode = true
		player.frozen = true
		if await code_done:
			break
	level.take("code")
	snd("creak")
	s.open_door("C")
	item("key", s.spots["K"], "взять связку ключей", Color(1.0, 0.85, 0.3), Vector3(0.2, 0.08, 0.3), 0.85)
	await goal("key", "Заберите ключи в кабинете")
	level.take("key")
	snd("sting")
	if monster:
		monster.route = [s.pos(3, 6), s.pos(20, 6)]
		monster.position = monster.route[0]
		monster.way = []
		monster.chasing = false
	friends["К"].queue_free()
	friends.erase("К")
	await say([["Д", "Катька стояла в дверях… Где она?!"], ["М", "…все, кто шумит, идут в подвал…"], ["Я", "Димка, ключи у нас. Спускаемся за ними. Лестница там, где мы поднялись."]])
	safe_pos = s.spots["K"]
	spot("down", s.pos(2, 6), "спуститься в подвал", 2.4)
	await goal("down", "Вернитесь к лестнице и спуститесь в подвал")
	if level != lv:
		return
	await fade_to(1.0, 1.0)
	chapter = 3
	ch_cellar()

func ch_cellar() -> void:
	var tmp := School.new()
	tmp.plan = School.PLANS.cellar
	load_level("cellar", tmp.pos(1, 1), -PI * 0.75)
	tmp.free()
	var s: School = level
	var lv := level
	friend("Д", player.position + Vector3(0.8, 0, 0))
	card("Глава 4\nПодвал")
	await sleep(4.0)
	await say([["Д", "Саня, мне страшно. Только девчонкам не говори."], ["Я", "Мне тоже. Найдём их и уйдём."], ["М", "Поиграйте со мной. Верните мои вещи — и я отдам ваших."], ["М", "Мишка. Машинка. Варежка. И мамина открытка."]])
	spawn_monster([s.pos(12, 7), s.pos(23, 9), s.pos(13, 13), s.pos(1, 9), s.pos(13, 5), s.pos(23, 1)], 0.95)
	item("bear", s.spots["1"], "взять плюшевого мишку", Color(0.6, 0.4, 0.2), Vector3(0.22, 0.3, 0.18), 0.2)
	item("car", s.spots["2"], "взять машинку", Color(0.9, 0.2, 0.2), Vector3(0.16, 0.12, 0.34), 0.1)
	item("mitten", s.spots["3"], "взять варежку", Color(0.3, 0.5, 0.9), Vector3(0.16, 0.06, 0.24), 0.1)
	item("card", s.spots["4"], "взять открытку", Color(0.95, 0.9, 0.8), Vector3(0.3, 0.02, 0.2), 0.1)
	var lines := {
		"bear": [["М", "Его зовут Топтыжка. Он тоже боится темноты."]],
		"car": [["Д", "«Волга»… У меня такая же была. Саня, он же просто пацан. Как мы."]],
		"mitten": [["М", "Другую я потерял, когда он тащил меня вниз."]],
		"card": [["", "«Мишенька, с Новым годом! Заберу тебя после праздников. Мама»."], ["Я", "Он так и не прочитал её…"]],
	}
	await collect(lines.keys(), "Найдите вещи Миши. Не попадитесь Воспитателю", func(id, _n):
		safe_pos = player.position
		if monster and monster.position.distance_to(safe_pos) < 8.0:
			safe_pos = s.pos(1, 1)
		await say(lines[id]))
	await say([["М", "Спасибо… Они за железной дверью. Но там пар. Открой краны, как было тогда: красный, синий, жёлтый."]])
	var colors := {"vr": Color(1, 0.1, 0.1), "vb": Color(0.15, 0.35, 1), "vy": Color(1, 0.85, 0.1)}
	var where := {"vr": s.spots["V"], "vb": s.pos(17, 7), "vy": s.pos(9, 13)}
	for id in colors:
		item(id, where[id], "повернуть кран", colors[id], Vector3(0.4, 0.4, 0.12), 1.1)
	var order := ["vr", "vb", "vy"]
	var step := 0
	while step < 3:
		var id := await wait_any([order[step]] + order.filter(func(x): return x != order[step]), "Поверните краны: красный → синий → жёлтый (%d/3)" % step)
		snd("steam")
		if id == order[step]:
			step += 1
			safe_pos = player.position
		else:
			step = 0
			await say([["", "Труба взвыла. Все краны вернулись назад. Он это услышал!"]])
			if monster:
				monster.chasing = true
				monster.lost = 0.0
	for id in colors:
		level.take(id)
	s.open_door("G")
	snd("slam")
	await say([["Д", "Дверь открылась!"]])
	friend("К", s.spots["K"] + Vector3(0.3, 0, 0), false)
	friend("Л", s.spots["K"] + Vector3(-0.5, 0, -0.3), false)
	friends["К"].play("crouch")
	spot("girls", s.spots["K"], "помочь девчонкам", 2.4)
	await goal("girls", "Заберите Катю и Леру из котельной")
	level.take("girls")
	monster.active = false
	monster.visible = false
	await say([["К", "Саша! Мы кричали, а голоса не было."], ["Л", "Он стоял у двери и считал. «Раз, два, три, четыре…»"], ["Л", "А мальчик держал меня за руку, чтобы я не боялась."], ["М", "Теперь бегите. Он проснулся по-настоящему. Главная дверь. Ключ у тебя."]])
	friends["К"].set_meta("follow", true)
	friends["Л"].set_meta("follow", true)
	monster.visible = true
	monster.active = true
	monster.position = s.pos(12, 7)
	monster.route = [s.pos(12, 7), s.pos(23, 11), s.pos(23, 1)]
	monster.speed_mul = 0.85
	monster.way = []
	safe_pos = s.spots["K"]
	spot("up", s.pos(1, 1), "подняться наверх", 2.4)
	await goal("up", "Бегите назад к лестнице!")
	if level != lv:
		return
	await fade_to(1.0, 0.6)
	chapter = 4
	ch_escape()

func ch_escape() -> void:
	var tmp := School.new()
	tmp.plan = School.PLANS.floor1
	load_level("floor1", tmp.pos(20, 10), PI / 2)
	tmp.free()
	var s: School = level
	var lv := level
	for k in ["Д", "К", "Л"]:
		friend(k, player.position + Vector3(0.4 * friends.size(), 0, 0.3))
	s.power(true)
	card("Глава 5\nОтбой")
	await sleep(4.0)
	await say([["Я", "Главная дверь в холле. Бежим!"]])
	spawn_monster([s.pos(1, 5), s.pos(22, 5)], 1.0)
	spot("unlock", s.pos(11.5, 10.6), "открыть замок ключом", 2.4)
	await goal("unlock", "Откройте главную дверь")
	level.take("unlock")
	monster.active = false
	snd("slam")
	await say([["", "Ключ проворачивается. Цепь падает."], ["М", "Григорий Петрович… я здесь. Все уже ушли домой. Можно спать."], ["", "Высокая фигура останавливается. Долго смотрит на мальчика. И медленно берёт его за руку."], ["М", "С Новым годом, ребята."]])
	if level != lv:
		return
	await fade_to(1.0, 2.0)
	ending()

func ending() -> void:
	load_level("morning", Vector3(0, 0.1, 0), 0.0)
	var t: Town = level
	player.position = t.spots["end"]
	var ghost_at: Vector3 = t.spots["ghost"]
	player.look_at(Vector3(ghost_at.x, player.position.y, ghost_at.z))
	var face_yaw := player.rotation.y
	player.light.visible = false
	for i in 3:
		friend(["Д", "К", "Л"][i], t.dw(Vector3(1.0 + i * 1.6, 0, 14.5)), false)
		friends[["Д", "К", "Л"][i]].face(player.position)
	player.frozen = true
	obj.text = ""
	await fade_to(0.0, 2.5)
	await say([["Д", "Уже утро… Сколько мы там были?"], ["К", "У меня часы стоят. На шести ноль семи."], ["Л", "Дед стоит у забора. Он искал нас."], ["", "Старый сторож долго смотрит на окна. Потом снимает шапку."], ["Я", "Мы никому не расскажем. Всё равно не поверят."]])
	var ghost := Person.make("boy1")
	t.add_child(ghost)
	ghost.position = ghost_at
	ghost.rotation.y = Town.DORM_YAW
	ghost.play("wave")
	t.omni(ghost_at + Vector3(-0.9, 1.6, -0.3), Color(1, 0.8, 0.5), 2.5, 4)
	var tw := create_tween()
	tw.tween_property(player, "rotation:y", face_yaw, 2.0)
	tw.parallel().tween_property(player.cam, "rotation:x", 0.24, 2.0)
	player.cam.fov = 45
	await say([["", "В окне второго этажа стоит мальчик. Он машет рукой."]])
	await sleep(3.0)
	await fade_to(1.0, 3.0)
	var l := _lbl(ui, 40, Control.PRESET_FULL_RECT)
	l.horizontal_alignment = HORIZONTAL_ALIGNMENT_CENTER
	l.vertical_alignment = VERTICAL_ALIGNMENT_CENTER
	l.text = "ЗАБРОШКА 6:07\n\nКонец.\n\nКарта: © участники OpenStreetMap (ODbL)\nМодели людей: Microsoft Rocketbox (MIT)\nВетка ели и кора: ez-tree, Daniel Greenheck (MIT)\nДвижок: Godot Engine (MIT)"
	DirAccess.remove_absolute(SAVE)
	sub.text = ""
	if bot:
		print("BOT END ok. walk_m=", stats.get("walk"), " goals=", stats)
		get_tree().quit()
		return
	await sleep(12.0)
	get_tree().reload_current_scene()
