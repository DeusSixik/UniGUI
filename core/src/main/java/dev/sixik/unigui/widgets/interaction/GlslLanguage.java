package dev.sixik.unigui.widgets.interaction;

/**
 * Подсветка GLSL 1.20–3.30: ключевые слова, типы, квалификаторы, встроенные переменные {@code gl_*}, директивы
 * препроцессора ({@code #version}, {@code #define}) и вызовы функций. Файлы {@code .fsh}, {@code .vsh},
 * {@code .glsl}, {@code .frag}, {@code .vert}.
 */
public final class GlslLanguage {
    /**
     * Язык GLSL; зарегистрирован в {@link CodeLanguages}.
     */
    public static final KeywordLanguage INSTANCE = KeywordLanguage.builder("glsl")
            .displayName("GLSL")
            .fileExtensions("glsl", "fsh", "vsh", "frag", "vert")
            .keywords("if", "else", "for", "while", "do", "break", "continue", "return", "discard", "switch", "case",
                    "default", "struct", "const", "uniform", "in", "out", "inout", "attribute", "varying", "flat",
                    "smooth", "noperspective", "centroid", "invariant", "layout", "precision", "highp", "mediump",
                    "lowp")
            .types("void", "bool", "int", "uint", "float", "vec2", "vec3", "vec4", "bvec2", "bvec3", "bvec4",
                    "ivec2", "ivec3", "ivec4", "uvec2", "uvec3", "uvec4", "mat2", "mat3", "mat4", "mat2x2", "mat2x3",
                    "mat2x4", "mat3x2", "mat3x3", "mat3x4", "mat4x2", "mat4x3", "mat4x4", "sampler1D", "sampler2D",
                    "sampler3D", "samplerCube", "sampler2DRect", "sampler2DArray", "sampler2DShadow", "samplerBuffer",
                    "isampler2D", "usampler2D")
            .constants("true", "false", "gl_FragColor", "gl_FragData", "gl_FragCoord", "gl_FrontFacing",
                    "gl_FragDepth", "gl_PointCoord", "gl_Position", "gl_PointSize", "gl_VertexID", "gl_InstanceID",
                    "gl_Vertex", "gl_Color", "gl_MultiTexCoord0", "gl_TexCoord", "gl_ModelViewProjectionMatrix",
                    "gl_ModelViewMatrix", "gl_ProjectionMatrix", "gl_NormalMatrix", "gl_Normal")
            .annotations('#')
            .quotes("\"")
            .lineComment("//")
            .blockComment("/*", "*/")
            .build();

    private GlslLanguage() {
    }
}
