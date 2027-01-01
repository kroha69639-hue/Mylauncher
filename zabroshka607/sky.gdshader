shader_type sky;
uniform vec3 top : source_color = vec3(0.012, 0.022, 0.065);
uniform vec3 horizon : source_color = vec3(0.13, 0.14, 0.24);
uniform float stars = 1.0;
float hash(vec3 p) { return fract(sin(dot(p, vec3(12.9898, 78.233, 37.719))) * 43758.5453); }
void sky() {
	float y = clamp(EYEDIR.y, 0.0, 1.0);
	vec3 c = mix(horizon, top, pow(y, 0.45));
	vec3 cell = floor(EYEDIR * 220.0);
	c += vec3(step(0.9972, hash(cell))) * stars * y * (0.4 + 0.6 * hash(cell + 1.0));
	float m = dot(EYEDIR, normalize(vec3(-0.45, 0.42, -0.8)));
	c += vec3(0.9, 0.92, 0.85) * smoothstep(0.99962, 0.99975, m) * stars;
	c += vec3(0.25, 0.3, 0.45) * pow(max(m, 0.0), 300.0) * stars;
	COLOR = c;
}
