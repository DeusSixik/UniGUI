package dev.sixik.unigui.xaml.shader.nodes;

import dev.sixik.unigui.xaml.logic.node.*;
import dev.sixik.unigui.xaml.shader.*;

/**
 * Цвет: смешивание слоёв, HSV и градиент.
 */
public final class ColorNodes {
    static final String HSV_TO_RGB = """
            vec3 sg_hsvToRgb(vec3 c) {
                vec3 p = abs(fract(c.xxx + vec3(1.0, 2.0 / 3.0, 1.0 / 3.0)) * 6.0 - 3.0);
                return c.z * mix(vec3(1.0), clamp(p - 1.0, 0.0, 1.0), c.y);
            }
            """;
    static final String RGB_TO_HSV = """
            vec3 sg_rgbToHsv(vec3 c) {
                float high = max(c.r, max(c.g, c.b));
                float low = min(c.r, min(c.g, c.b));
                float delta = high - low;
                float h = 0.0;
                if (delta > 0.0) {
                    if (high == c.r) h = mod((c.g - c.b) / delta, 6.0);
                    else if (high == c.g) h = (c.b - c.r) / delta + 2.0;
                    else h = (c.r - c.g) / delta + 4.0;
                    h /= 6.0;
                }
                return vec3(h, high > 0.0 ? delta / high : 0.0, high);
            }
            """;

    private ColorNodes() {
    }

    /**
     * Накладывает слой на основу, как режимы слоёв в редакторах картинок.
     */
    @GraphNode(id = "Color.Blend", title = "Blend", category = "Color", providers = ShaderGraphNodes.class)
    public static final class Blend extends ShaderNode {
        @NodeAttribute(options = {"normal", "multiply", "screen", "add", "overlay"}, initial = "normal")
        public String mode = "normal";
        @InputPort(type = "vec3", initial = "0")
        public ShaderValue base;
        @InputPort(type = "vec3", initial = "1")
        public ShaderValue blend;
        @InputPort(type = "float", initial = "1")
        public ShaderValue opacity;
        @OutputPort(id = "out", type = "vec3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            ShaderValue layered = switch (mode) {
                case "multiply" -> code.value(ShaderTypes.VEC3, "%s * %s", base, blend);
                case "screen" -> code.value(ShaderTypes.VEC3, "1.0 - (1.0 - %s) * (1.0 - %s)", base, blend);
                case "add" -> code.value(ShaderTypes.VEC3, "%s + %s", base, blend);
                case "overlay" -> code.value(ShaderTypes.VEC3,
                        "mix(2.0 * %s * %s, 1.0 - 2.0 * (1.0 - %s) * (1.0 - %s), step(0.5, %s))",
                        base, blend, base, blend, base);
                default -> blend;
            };
            result = code.value(ShaderTypes.VEC3, "mix(%s, %s, %s)", base, layered, opacity);
        }
    }

    @GraphNode(id = "Color.HsvToRgb", title = "HSV to RGB", category = "Color",
            description = "Hue, saturation and value, each 0..1, to RGB.", providers = ShaderGraphNodes.class)
    public static final class HsvToRgb extends ShaderNode {
        @InputPort(id = "in", type = "vec3", initial = "0, 1, 1")
        public ShaderValue source;
        @OutputPort(id = "out", type = "vec3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC3, code.function("sg_hsvToRgb", HSV_TO_RGB) + "(%s)", source);
        }
    }

    @GraphNode(id = "Color.RgbToHsv", title = "RGB to HSV", category = "Color", providers = ShaderGraphNodes.class)
    public static final class RgbToHsv extends ShaderNode {
        @InputPort(id = "in", type = "vec3")
        public ShaderValue source;
        @OutputPort(id = "out", type = "vec3")
        public ShaderValue result;

        @Override
        protected void emit(ShaderCode code) {
            result = code.value(ShaderTypes.VEC3, code.function("sg_rgbToHsv", RGB_TO_HSV) + "(%s)", source);
        }
    }

    /**
     * Градиент из 2–8 точек: цвет по положению {@code t}.
     */
    @GraphNode(id = "Color.Gradient", title = "Gradient", category = "Color", providers = ShaderGraphNodes.class)
    public static final class Gradient extends ShaderNode {
        @NodeAttribute(min = 2, max = 8, initial = "2")
        public int count = 2;
        @InputPort(id = "t", type = "float")
        public ShaderValue position;
        @OutputPort(id = "out", type = "color")
        public ShaderValue result;

        @Override
        protected void shape(NodePorts ports) {
            for (int i = 0; i < count; i++) {
                ports.input("color" + i, ShaderTypes.COLOR);
                ports.input("position" + i, ShaderTypes.FLOAT);
                double gray = i / (double) (count - 1);
                initial("color" + i, gray + ", " + gray + ", " + gray + ", 1");
                initial("position" + i, ShaderTypes.number(gray));
            }
        }

        @Override
        protected void emit(ShaderCode code) {
            ShaderValue color = in("color0");
            for (int i = 1; i < count; i++) {
                color = code.value(ShaderTypes.COLOR, "mix(%s, %s, clamp((%s - %s) / max(%s - %s, 0.00001), 0.0, 1.0))",
                        color, in("color" + i), position, in("position" + (i - 1)), in("position" + i),
                        in("position" + (i - 1)));
            }
            result = color;
        }
    }
}
