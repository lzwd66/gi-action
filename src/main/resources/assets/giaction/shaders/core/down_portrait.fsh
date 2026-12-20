#version 150

uniform sampler2D Sampler0;
in vec2 texCoord0;
out vec4 fragColor;

void main() {
    vec3 face = texture(Sampler0, texCoord0).rgb;
    vec4 hat = texture(Sampler0, texCoord0 + vec2(0.5, 0.0));
    float gray = dot(mix(face, hat.rgb, hat.a), vec3(0.299, 0.587, 0.114));
    fragColor = vec4(vec3(0.08 + 0.72 * gray), 1.0);
}
