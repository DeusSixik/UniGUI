package dev.sixik.unigui.backend.minecraft_impl;

/**
 * GL compute programs for current-frame reversed depth and indexed indirect draws.
 */
final class TerrainOcclusionShaders {
    /**
     * Minecraft can expose the compute extensions in a 3.3 context.
     */
    static final String EXTENSION_HEADER = """
            #version 330 core
            #extension GL_ARB_compute_shader : require
            #extension GL_ARB_shader_storage_buffer_object : require
            """;

    /**
     * Min-reduces the depth buffer into 8-pixel tiles, then reduces pairs of tiles into higher levels.
     */
    static final String REDUCE = """
            layout(local_size_x = 8, local_size_y = 8) in;
            layout(std430, binding = 0) buffer DepthPyramid { float depth[]; };
            uniform sampler2D SceneDepth;
            uniform ivec3 Source;
            uniform ivec3 Destination;
            void main() {
                ivec2 tile = ivec2(gl_GlobalInvocationID.xy);
                if (any(greaterThanEqual(tile, Destination.xy))) return;
                float farthest = 1.0;
                if (Source.z < 0) {
                    ivec2 base = tile * 8;
                    for (int y = 0; y < 8; y++) for (int x = 0; x < 8; x++) {
                        ivec2 pixel = base + ivec2(x, y);
                        if (all(lessThan(pixel, Source.xy)))
                            farthest = min(farthest, texelFetch(SceneDepth, pixel, 0).r);
                    }
                } else {
                    ivec2 base = tile * 2;
                    for (int y = 0; y < 2; y++) for (int x = 0; x < 2; x++) {
                        ivec2 pixel = base + ivec2(x, y);
                        if (all(lessThan(pixel, Source.xy)))
                            farthest = min(farthest, depth[Source.z + pixel.y * Source.x + pixel.x]);
                    }
                }
                depth[Destination.z + tile.y * Destination.x + tile.x] = farthest;
            }
            """;

    /**
     * Projects conservative bounds and writes zero-instance draws for hidden or out-of-frustum meshes.
     */
    static final String CULL = """
            layout(local_size_x = 64) in;
            struct Bounds { vec4 lo; vec4 hi; uvec4 geometry; };
            struct Draw { uint count; uint instances; uint firstIndex; int baseVertex; uint baseInstance; };
            layout(std430, binding = 0) readonly buffer DepthPyramid { float depth[]; };
            layout(std430, binding = 1) readonly buffer Candidates { Bounds bounds[]; };
            layout(std430, binding = 2) buffer SeedCommands { Draw seed[]; };
            layout(std430, binding = 3) writeonly buffer LateCommands { Draw late[]; };
            uniform mat4 Clip;
            uniform vec2 ViewSize;
            uniform ivec2 TargetSize;
            uniform int Count;
            uniform int Levels;
            uniform ivec3 Pyramid[16];
            
            // NDC is canonical [-1,1]. Minecraft's reversed window depth is (1 - ndc.z) / 2.
            bool visible(Bounds b) {
                int outside = 63;
                bool crossesNear = false;
                vec2 lo = vec2( 3.4e38);
                vec2 hi = vec2(-3.4e38);
                float nearest = 0.0;
                for (int corner = 0; corner < 8; corner++) {
                    vec3 v = vec3((corner & 1) == 0 ? b.lo.x : b.hi.x,
                                  (corner & 2) == 0 ? b.lo.y : b.hi.y,
                                  (corner & 4) == 0 ? b.lo.z : b.hi.z);
                    vec4 p = Clip * vec4(v, 1.0);
                    float pad = 0.00001 * max(1.0, abs(p.w));
                    int planes = (p.x < -p.w - pad ? 1 : 0) | (p.x > p.w + pad ? 2 : 0)
                               | (p.y < -p.w - pad ? 4 : 0) | (p.y > p.w + pad ? 8 : 0)
                               | (p.z < -p.w - pad ? 16 : 0) | (p.z > p.w + pad ? 32 : 0);
                    outside &= planes;
                    if (p.w <= pad || p.z <= -p.w + pad) {
                        crossesNear = true;
                        continue;
                    }
                    vec3 ndc = p.xyz / p.w;
                    lo = min(lo, ndc.xy);
                    hi = max(hi, ndc.xy);
                    nearest = max(nearest, 0.5 - ndc.z * 0.5);
                }
                if (outside != 0) return false;
                if (crossesNear || Levels == 0) return true;
                // Scene3D draws into the upper-left part of a pooled target.
                vec2 origin = vec2(0.0, float(TargetSize.y) - ViewSize.y);
                vec2 a = (clamp(lo, -1.0, 1.0) * 0.5 + 0.5) * ViewSize + origin - 2.0;
                vec2 bPixel = (clamp(hi, -1.0, 1.0) * 0.5 + 0.5) * ViewSize + origin + 2.0;
                ivec2 lastPixel = TargetSize - 1;
                ivec2 low = clamp(ivec2(floor(a)), ivec2(0), lastPixel) / 8;
                ivec2 high = clamp(ivec2(floor(bPixel)), ivec2(0), lastPixel) / 8;
                int level = 0;
                while (level + 1 < Levels && any(greaterThan(high - low, ivec2(1)))) {
                    level++;
                    low /= 2;
                    high /= 2;
                }
                ivec3 info = Pyramid[level];
                for (int y = low.y; y <= high.y; y++) for (int x = low.x; x <= high.x; x++) {
                    if (depth[info.z + y * info.x + x] <= nearest + 0.00002) return true;
                }
                return false;
            }
            void main() {
                uint id = gl_GlobalInvocationID.x;
                if (id >= uint(Count)) return;
                Bounds b = bounds[id];
                bool wasDrawn = seed[id].instances != 0u;
                bool keep = visible(b);
                seed[id] = Draw(b.geometry.x, keep ? 1u : 0u, b.geometry.y, int(b.geometry.z), 0u);
                late[id] = Draw(b.geometry.x, keep && !wasDrawn ? 1u : 0u, b.geometry.y, int(b.geometry.z), 0u);
            }
            """;
}
