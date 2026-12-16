package dev.sixik.unigui.xaml.shader.nodes;

import dev.sixik.unigui.xaml.logic.node.*;
import dev.sixik.unigui.xaml.shader.*;

/**
 * Текстуры, шум, клетки, фигуры по расстоянию (SDF) и преобразования UV. Входы {@code uv} без провода берут
 * {@code UV} цели, {@code position} у фигур — положение внутри виджета в единицах интерфейса.
 */
public final class PatternNodes {
    static final String HASH = """
            float sg_hash(vec2 p) {
                p = fract(p * vec2(123.34, 456.21));
                p += dot(p, p + 45.32);
                return fract(p.x * p.y);
            }
            """;
    static final String HASH2 = """
            vec2 sg_hash2(vec2 p) {
                return fract(sin(vec2(dot(p, vec2(127.1, 311.7)), dot(p, vec2(269.5, 183.3)))) * 43758.5453);
            }
            """;
    static final String VALUE_NOISE = """
            float sg_valueNoise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                vec2 u = f * f * (3.0 - 2.0 * f);
                float a = sg_hash(i);
                float b = sg_hash(i + vec2(1.0, 0.0));
                float c = sg_hash(i + vec2(0.0, 1.0));
                float d = sg_hash(i + vec2(1.0, 1.0));
                return mix(mix(a, b, u.x), mix(c, d, u.x), u.y);
            }
            """;
    static final String GRADIENT_NOISE = """
            float sg_gradientNoise(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                vec2 u = f * f * (3.0 - 2.0 * f);
                float a = dot(sg_hash2(i) * 2.0 - 1.0, f);
                float b = dot(sg_hash2(i + vec2(1.0, 0.0)) * 2.0 - 1.0, f - vec2(1.0, 0.0));
                float c = dot(sg_hash2(i + vec2(0.0, 1.0)) * 2.0 - 1.0, f - vec2(0.0, 1.0));
                float d = dot(sg_hash2(i + vec2(1.0, 1.0)) * 2.0 - 1.0, f - vec2(1.0, 1.0));
                return mix(mix(a, b, u.x), mix(c, d, u.x), u.y) * 0.5 + 0.5;
            }
            """;
    static final String VORONOI = """
            vec2 sg_voronoi(vec2 p) {
                vec2 i = floor(p);
                vec2 f = fract(p);
                float best = 8.0;
                float cell = 0.0;
                for (int y = -1; y <= 1; y++) {
                    for (int x = -1; x <= 1; x++) {
                        vec2 g = vec2(float(x), float(y));
                        float d = length(g + sg_hash2(i + g) - f);
                        if (d < best) {
                            best = d;
                            cell = sg_hash(i + g);
                        }
                    }
                }
                return vec2(best, cell);
            }
            """;
    static final String ROUNDED_BOX = """
            float sg_roundedBox(vec2 p, vec2 size, float radius) {
                float r = clamp(radius, 0.0, min(size.x, size.y) * 0.5);
                vec2 q = abs(p - size * 0.5) - size * 0.5 + r;
                return length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - r;
            }
            """;
    static final String SEGMENT = """
            float sg_segment(vec2 p, vec2 a, vec2 b) {
                vec2 pa = p - a;
                vec2 ba = b - a;
                float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.00000001), 0.0, 1.0);
                return length(pa - ba * h);
            }
            """;

    private PatternNodes() {
    }

    // ------------------------------------------------------------------ текстура

    @GraphNode(id = "Texture.Sample", title = "Sample Texture", category = "Texture",
            description = "Color of a texture parameter at UV.", providers = ShaderGraphNodes.class)
    public static final class SampleTexture extends ShaderNode {
        @InputPort(type = "texture", required = true)
        public ShaderValue texture;
        @InputPort(type = "vec2")
        public ShaderValue uv;
        @OutputPort(type = "color")
        public ShaderValue rgba;
        @OutputPort(type = "vec3")
        public ShaderValue rgb;
        @OutputPort(type = "float")
        public ShaderValue a;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("uv", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            rgba = code.texture(texture, uv);
            rgb = code.inline(ShaderTypes.VEC3, "%s.rgb", rgba);
            a = code.inline(ShaderTypes.FLOAT, "%s.a", rgba);
        }
    }

    // ------------------------------------------------------------------ узоры

    @GraphNode(id = "Procedural.Noise", title = "Noise", category = "Procedural",
            description = "Smooth noise 0..1: value (blocky) or gradient (Perlin-like).", providers = ShaderGraphNodes.class)
    public static final class Noise extends ShaderNode {
        @NodeAttribute(options = {"gradient", "value"}, initial = "gradient")
        public String kind = "gradient";
        @InputPort(type = "vec2")
        public ShaderValue uv;
        @InputPort(type = "float", initial = "10")
        public ShaderValue scale;
        @OutputPort(id = "out", type = "float")
        public ShaderValue result;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("uv", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            String name;
            if (kind.equals("value")) {
                code.function("sg_hash", HASH);
                name = code.function("sg_valueNoise", VALUE_NOISE);
            } else {
                code.function("sg_hash2", HASH2);
                name = code.function("sg_gradientNoise", GRADIENT_NOISE);
            }
            result = code.value(ShaderTypes.FLOAT, name + "(%s * %s)", uv, scale);
        }
    }

    @GraphNode(id = "Procedural.Voronoi", title = "Voronoi", category = "Procedural",
            description = "Cells: distance to the nearest cell point and a random 0..1 per cell.",
            providers = ShaderGraphNodes.class)
    public static final class Voronoi extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue uv;
        @InputPort(type = "float", initial = "5")
        public ShaderValue scale;
        @OutputPort(type = "float")
        public ShaderValue distance;
        @OutputPort(type = "float")
        public ShaderValue cell;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("uv", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            code.function("sg_hash", HASH);
            code.function("sg_hash2", HASH2);
            code.function("sg_voronoi", VORONOI);
            ShaderValue both = code.value(ShaderTypes.VEC2, "sg_voronoi(%s * %s)", uv, scale);
            distance = code.inline(ShaderTypes.FLOAT, "%s.x", both);
            cell = code.inline(ShaderTypes.FLOAT, "%s.y", both);
        }
    }

    @GraphNode(id = "Procedural.Checker", title = "Checker", category = "Procedural",
            description = "0 and 1 in a checkerboard.", providers = ShaderGraphNodes.class)
    public static final class Checker extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue uv;
        @InputPort(type = "vec2", initial = "8")
        public ShaderValue scale;
        @OutputPort(id = "out", type = "float")
        public ShaderValue result;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("uv", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            ShaderValue cells = code.value(ShaderTypes.VEC2, "floor(%s * %s)", uv, scale);
            result = code.value(ShaderTypes.FLOAT, "mod(%s.x + %s.y, 2.0)", cells, cells);
        }
    }

    // ------------------------------------------------------------------ фигуры

    @GraphNode(id = "SDF.Circle", title = "Circle", category = "SDF",
            description = "Distance to a circle: negative inside, positive outside.", providers = ShaderGraphNodes.class)
    public static final class Circle extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue position;
        @InputPort(type = "vec2", initial = "0.5")
        public ShaderValue center;
        @InputPort(type = "float", initial = "0.5")
        public ShaderValue radius;
        @OutputPort(type = "float")
        public ShaderValue distance;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("position", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            distance = code.value(ShaderTypes.FLOAT, "length(%s - %s) - %s", position, center, radius);
        }
    }

    @GraphNode(id = "SDF.RoundedRectangle", title = "Rounded Rectangle", category = "SDF",
            description = "Distance to a rectangle from (0, 0) to Size with rounded corners; by default the widget itself.",
            providers = ShaderGraphNodes.class)
    public static final class RoundedRectangle extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue position;
        @InputPort(type = "vec2", initial = "1")
        public ShaderValue size;
        @InputPort(type = "float", initial = "4")
        public ShaderValue radius;
        @OutputPort(type = "float")
        public ShaderValue distance;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("position", "BoxPosition");
            fromInput("size", "BoxSize");
        }

        @Override
        protected void emit(ShaderCode code) {
            distance = code.value(ShaderTypes.FLOAT, code.function("sg_roundedBox", ROUNDED_BOX) + "(%s, %s, %s)",
                    position, size, radius);
        }
    }

    @GraphNode(id = "SDF.Line", title = "Line", category = "SDF",
            description = "Distance to the segment from A to B.", providers = ShaderGraphNodes.class)
    public static final class Line extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue position;
        @InputPort(type = "vec2", initial = "0, 0.5")
        public ShaderValue a;
        @InputPort(type = "vec2", initial = "1, 0.5")
        public ShaderValue b;
        @OutputPort(type = "float")
        public ShaderValue distance;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("position", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            distance = code.value(ShaderTypes.FLOAT, code.function("sg_segment", SEGMENT) + "(%s, %s, %s)",
                    position, a, b);
        }
    }

    @GraphNode(id = "SDF.Fill", title = "Fill", category = "SDF",
            description = "1 inside the shape, 0 outside, with a soft edge Softness wide.", providers = ShaderGraphNodes.class)
    public static final class Fill extends ShaderNode {
        @InputPort(type = "float", required = true)
        public ShaderValue distance;
        @InputPort(type = "float", initial = "1")
        public ShaderValue softness;
        @OutputPort(type = "float")
        public ShaderValue mask;

        @Override
        protected void emit(ShaderCode code) {
            ShaderValue half = code.value(ShaderTypes.FLOAT, "max(%s * 0.5, 0.0001)", softness);
            mask = code.value(ShaderTypes.FLOAT, "1.0 - smoothstep(-%s, %s, %s)", half, half, distance);
        }
    }

    @GraphNode(id = "SDF.Stroke", title = "Stroke", category = "SDF",
            description = "1 on the outline Width wide, 0 elsewhere.", providers = ShaderGraphNodes.class)
    public static final class Stroke extends ShaderNode {
        @InputPort(type = "float", required = true)
        public ShaderValue distance;
        @InputPort(type = "float", initial = "1")
        public ShaderValue width;
        @InputPort(type = "float", initial = "1")
        public ShaderValue softness;
        @OutputPort(type = "float")
        public ShaderValue mask;

        @Override
        protected void emit(ShaderCode code) {
            ShaderValue half = code.value(ShaderTypes.FLOAT, "max(%s * 0.5, 0.0001)", softness);
            ShaderValue edge = code.value(ShaderTypes.FLOAT, "abs(%s) - %s * 0.5", distance, width);
            mask = code.value(ShaderTypes.FLOAT, "1.0 - smoothstep(-%s, %s, %s)", half, half, edge);
        }
    }

    // ------------------------------------------------------------------ UV

    @GraphNode(id = "UV.TilingOffset", title = "Tiling and Offset", category = "UV", providers = ShaderGraphNodes.class)
    public static final class TilingOffset extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue uv;
        @InputPort(type = "vec2", initial = "1")
        public ShaderValue tiling;
        @InputPort(type = "vec2", initial = "0")
        public ShaderValue offset;
        @OutputPort(id = "out", type = "vec2")
        public ShaderValue result;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("uv", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC2, "%s * %s + %s", uv, tiling, offset);
        }
    }

    @GraphNode(id = "UV.Rotate", title = "Rotate", category = "UV",
            description = "Turns UV around Center by Angle in radians.", providers = ShaderGraphNodes.class)
    public static final class Rotate extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue uv;
        @InputPort(type = "vec2", initial = "0.5")
        public ShaderValue center;
        @InputPort(type = "float", initial = "0")
        public ShaderValue angle;
        @OutputPort(id = "out", type = "vec2")
        public ShaderValue result;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("uv", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            ShaderValue s = code.value(ShaderTypes.FLOAT, "sin(%s)", angle);
            ShaderValue c = code.value(ShaderTypes.FLOAT, "cos(%s)", angle);
            ShaderValue d = code.value(ShaderTypes.VEC2, "%s - %s", uv, center);
            result = code.value(ShaderTypes.VEC2, "vec2(%s.x * %s - %s.y * %s, %s.x * %s + %s.y * %s) + %s",
                    d, c, d, s, d, s, d, c, center);
        }
    }

    @GraphNode(id = "UV.Polar", title = "Polar Coordinates", category = "UV",
            description = "x: distance from Center, y: angle around it 0..1.", providers = ShaderGraphNodes.class)
    public static final class Polar extends ShaderNode {
        @InputPort(type = "vec2")
        public ShaderValue uv;
        @InputPort(type = "vec2", initial = "0.5")
        public ShaderValue center;
        @OutputPort(id = "out", type = "vec2")
        public ShaderValue result;

        @Override
        protected void shape(NodePorts ports) {
            fromInput("uv", "UV");
        }

        @Override
        protected void emit(ShaderCode code) {
            ShaderValue d = code.value(ShaderTypes.VEC2, "%s - %s", uv, center);
            result = code.value(ShaderTypes.VEC2, "vec2(length(%s), atan(%s.y, %s.x) / 6.2831853 + 0.5)", d, d, d);
        }
    }
}
