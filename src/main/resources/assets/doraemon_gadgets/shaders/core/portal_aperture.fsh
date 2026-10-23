#version 150
uniform sampler2D Sampler0;
uniform vec2 ScreenSize;
uniform float Ready;
uniform float Time;
out vec4 fragColor;
void main() {
    vec2 uv = gl_FragCoord.xy / ScreenSize;
    float ripple = 0.5 + 0.5 * sin(length(uv - vec2(0.5)) * 100.0 - Time * 3.0);
    vec3 waiting = mix(vec3(0.045, 0.075, 0.13), vec3(0.12, 0.3, 0.4), ripple);
    fragColor = vec4(Ready > 0.5 ? texture(Sampler0, uv).rgb : waiting, 1.0);
}
