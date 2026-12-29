#version 330

#moj_import <minecraft:globals.glsl>
#moj_import <minecraft:dynamictransforms.glsl>
#moj_import <minecraft:projection.glsl>

in vec3 Position;
in vec4 Color;
in vec3 Normal;
in float LineWidth;

out vec4 vertexColor;

// Pulls the line very slightly towards the camera so it does not z-fight with block faces.
const float SHRINK = 0.996;

void main() {
    mat4 shrink = mat4(SHRINK);
    shrink[3][3] = 1.0;

    vec4 clipStart = ProjMat * shrink * ModelViewMat * vec4(Position, 1.0);
    vec4 clipEnd = ProjMat * shrink * ModelViewMat * vec4(Position + Normal, 1.0);

    vec3 ndcStart = clipStart.xyz / clipStart.w;
    vec3 ndcEnd = clipEnd.xyz / clipEnd.w;

    vec2 dir = normalize((ndcEnd.xy - ndcStart.xy) * ScreenSize);
    vec2 offset = vec2(-dir.y, dir.x) * LineWidth / ScreenSize;

    // No flip by the sign of offset.x as in vanilla: for almost vertical lines rounding could flip only one end, which
    // twists the line. Culling is off, so the winding does not matter.
    float side = (gl_VertexID % 2 == 0) ? 1.0 : -1.0;
    gl_Position = vec4((ndcStart + vec3(offset * side, 0.0)) * clipStart.w, clipStart.w);

    vertexColor = Color;
}
