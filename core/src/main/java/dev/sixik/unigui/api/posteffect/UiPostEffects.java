package dev.sixik.unigui.api.posteffect;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderProvider;
import dev.sixik.unigui.api.render.shaders.ShaderProviders;
import dev.sixik.unigui.api.render.shaders.ShaderSource;

import java.util.Map;
import java.util.Optional;

/**
 * Standard UI PostEffect ids and built-in UniGUI shader sources.
 *
 * <p>Built-in effects serve as basic building blocks for HUD/overlay/editor presets. Users
 * can register their own {@link UiPostEffectDefinition} and {@link ShaderProvider}, while these ids provide
 * a ready-to-use minimal set: passthrough, tint, vignette, barrel distortion, chromatic aberration, and
 * scanline.</p>
 */
@WikiPage(
        title = "UiPostEffects",
        slug = "ui-post-effects",
        category = "<key:ui.post.effects.category>",
        summary = "<key:ui.post.effects.summary>",
        order = 10
)
@WikiSection(
        title = "<key:ui.post.effects.section.overview.title>",
        markdown = "<key:ui.post.effects.section.overview.body>",
        order = 10
)
@WikiSection(
        title = "<key:ui.post.effects.section.usage.title>",
        markdown = "<key:ui.post.effects.section.usage.body>",
        order = 20
)
@WikiExample(
        title = "<key:ui.post.effects.example.vignette.title>",
        code = "<key:ui.post.effects.example.vignette.code>",
        order = 30
)
@AiDoc(
        summary = "Standard catalog of built-in post-processing effects, GLSL shaders, and helper factory methods.",
        purpose = "Provides presets for vignette, tint, scanline, barrel distortion, chromatic aberration, and passthrough.",
        useWhen = {"Applying common post-processing filters to UniRenderLayer or creating built-in effect chains."},
        related = {"UiPostEffectChain", "UiPostEffectDefinition", "UiPostEffectRegistry"}
)
public final class UiPostEffects {
    public static final String PASSTHROUGH = "unigui:passthrough";
    public static final String TINT = "unigui:tint";
    public static final String VIGNETTE = "unigui:vignette";
    public static final String BARREL_DISTORTION = "unigui:barrel_distortion";
    public static final String CHROMATIC_ABERRATION = "unigui:chromatic_aberration";
    public static final String SCANLINE = "unigui:scanline";

    private static final ShaderProvider BUILTIN_SHADER_PROVIDER = new BuiltinShaderProvider();
    private static volatile boolean providerRegistered;

    private UiPostEffects() {
    }

    /**
     * Registers standard effects and the shader provider in the global registries.
     *
     * <p>This method is idempotent: it is safe to call from a backend constructor, editor startup, and tests.</p>
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.ensure_registered.title>",
            summary = "<key:ui.post.effects.method.ensure_registered.summary>"
    )
    public static synchronized void ensureRegistered() {
        UiPostEffectRegistry registry = UiPostEffectRegistry.global();
        registry.register(passthrough());
        registry.register(tint());
        registry.register(vignette());
        registry.register(barrelDistortion());
        registry.register(chromaticAberration());
        registry.register(scanline());
        if (!providerRegistered) {
            ShaderProviders.register(BUILTIN_SHADER_PROVIDER);
            providerRegistered = true;
        }
    }

    /**
     * @return definition of a passthrough effect with no visual changes
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.passthrough.title>",
            summary = "<key:ui.post.effects.method.passthrough.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.passthrough.return>")
    public static UiPostEffectDefinition passthrough() {
        return UiPostEffectDefinition.create(PASSTHROUGH)
                .pass(UiPostEffectPass.shader(PASSTHROUGH).blendMode(UiPostEffectBlendMode.REPLACE))
                .build();
    }

    /**
     * @return definition of a color tint effect
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.tint.title>",
            summary = "<key:ui.post.effects.method.tint.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.tint.return>")
    public static UiPostEffectDefinition tint() {
        return UiPostEffectDefinition.create(TINT)
                .pass(UiPostEffectPass.shader(TINT).uniforms(uniforms -> uniforms
                        .vec4("color", 0.38f, 0.85f, 1.0f, 1.0f)
                        .floatValue("amount", 0.35f)))
                .build();
    }

    /**
     * @return definition of a vignette effect along layer edges
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.vignette.title>",
            summary = "<key:ui.post.effects.method.vignette.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.vignette.return>")
    public static UiPostEffectDefinition vignette() {
        return UiPostEffectDefinition.create(VIGNETTE)
                .pass(UiPostEffectPass.shader(VIGNETTE).uniforms(uniforms -> uniforms
                        .vec2("center", 0.5f, 0.5f)
                        .floatValue("radius", 0.72f)
                        .floatValue("softness", 0.30f)
                        .vec4("color", 0.0f, 0.0f, 0.0f, 1.0f)
                        .floatValue("amount", 0.35f)))
                .build();
    }

    /**
     * @return definition of barrel distortion for helmet/visor effects
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.barrel_distortion.title>",
            summary = "<key:ui.post.effects.method.barrel_distortion.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.barrel_distortion.return>")
    public static UiPostEffectDefinition barrelDistortion() {
        return UiPostEffectDefinition.create(BARREL_DISTORTION)
                .pass(UiPostEffectPass.shader(BARREL_DISTORTION).uniforms(uniforms -> uniforms
                        .vec2("center", 0.5f, 0.5f)
                        .floatValue("strength", 0.085f)
                        .floatValue("zoom", 1.02f)))
                .build();
    }

    /**
     * @return definition of chromatic aberration
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.chromatic_aberration.title>",
            summary = "<key:ui.post.effects.method.chromatic_aberration.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.chromatic_aberration.return>")
    public static UiPostEffectDefinition chromaticAberration() {
        return UiPostEffectDefinition.create(CHROMATIC_ABERRATION)
                .pass(UiPostEffectPass.shader(CHROMATIC_ABERRATION).uniforms(uniforms -> uniforms
                        .floatValue("amount", 0.0035f)
                        .vec2("direction", 1.0f, 0.2f)))
                .build();
    }

    /**
     * @return definition of a scanline effect
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.scanline.title>",
            summary = "<key:ui.post.effects.method.scanline.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.scanline.return>")
    public static UiPostEffectDefinition scanline() {
        return UiPostEffectDefinition.create(SCANLINE)
                .pass(UiPostEffectPass.shader(SCANLINE).uniforms(uniforms -> uniforms
                        .floatValue("density", 260.0f)
                        .floatValue("amount", 0.18f)
                        .floatSupplier("phase", () -> (System.nanoTime() % 1_000_000_000L) / 1_000_000_000.0f)))
                .build();
    }

    /**
     * @return chain referencing a registered standard effect
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.chain.title>",
            summary = "<key:ui.post.effects.method.chain.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.chain.return>")
    public static UiPostEffectChain chain(
            @WikiParameter(description = "<key:ui.post.effects.method.chain.effect_id>") String effectId) {
        ensureRegistered();
        return UiPostEffectChain.of(effectId);
    }

    /**
     * @return shader handle referencing a built-in PostEffect shader
     */
    @WikiMethod(
            title = "<key:ui.post.effects.method.shader.title>",
            summary = "<key:ui.post.effects.method.shader.summary>"
    )
    @WikiReturn("<key:ui.post.effects.method.shader.return>")
    public static ShaderHandle shader(
            @WikiParameter(description = "<key:ui.post.effects.method.shader.effect_id>") String effectId) {
        ensureRegistered();
        return ShaderHandle.resource(effectId);
    }

    @AiDoc(
            summary = "Internal shader provider serving GLSL fragment shader sources for built-in effects.",
            purpose = "Compiles fragment shaders for vignette, chromatic aberration, scanlines, and distortion.",
            useWhen = {"Interacting with built-in shader source loading."},
            related = {"UiPostEffects", "ShaderProvider"}
    )
    private static final class BuiltinShaderProvider implements ShaderProvider {
        private static final Map<String, String> SOURCES = Map.of(
                PASSTHROUGH, source("""
                        vec4 applyEffect(vec2 sourceUv, vec4 base) {
                            return base;
                        }
                        """),
                TINT, source("""
                        uniform vec4 color;
                        uniform float amount;
                        
                        vec4 applyEffect(vec2 sourceUv, vec4 base) {
                            float overlayAlpha = clamp(amount * color.a, 0.0, 1.0);
                            vec3 rgb = base.rgb * (1.0 - overlayAlpha) + color.rgb * overlayAlpha;
                            float alpha = base.a + (1.0 - base.a) * overlayAlpha;
                            return vec4(rgb, alpha);
                        }
                        """),
                VIGNETTE, source("""
                        uniform vec2 center;
                        uniform float radius;
                        uniform float softness;
                        uniform vec4 color;
                        uniform float amount;
                        
                        vec4 applyEffect(vec2 sourceUv, vec4 base) {
                            float dist = distance(sourceUv, center);
                            float edge = smoothstep(max(0.0, radius - softness), max(0.001, radius), dist);
                            float effectAlpha = clamp(edge * amount * color.a, 0.0, 1.0);
                            vec3 rgb = base.rgb * (1.0 - effectAlpha) + color.rgb * effectAlpha;
                            float alpha = base.a + (1.0 - base.a) * effectAlpha;
                            return vec4(rgb, alpha);
                        }
                        """), BARREL_DISTORTION, source("""
                        uniform vec2 center;
                        uniform float strength;
                        uniform float zoom;
                        
                        vec4 applyEffect(vec2 sourceUv, vec4 base) {
                            vec2 p = sourceUv - center;
                            float r2 = dot(p, p);
                            float safeZoom = max(0.01, zoom);
                            vec2 distortedUv = center + (p * (1.0 + strength * r2)) / safeZoom;
                            if (distortedUv.x < 0.0 || distortedUv.x > 1.0 || distortedUv.y < 0.0 || distortedUv.y > 1.0) {
                                return vec4(0.0);
                            }
                            return sampleSource(distortedUv);
                        }
                        """),
                CHROMATIC_ABERRATION, source("""
                        uniform float amount;
                        uniform vec2 direction;
                        
                        vec4 applyEffect(vec2 sourceUv, vec4 base) {
                            vec2 dir = direction;
                            float len = length(dir);
                            if (len < 0.0001) {
                                dir = vec2(1.0, 0.0);
                            } else {
                                dir /= len;
                            }
                            vec2 offset = dir * amount;
                            float r = sampleSource(sourceUv + offset).r;
                            float g = base.g;
                            float b = sampleSource(sourceUv - offset).b;
                            return vec4(r, g, b, base.a);
                        }
                        """),
                SCANLINE, source("""
                        uniform float density;
                        uniform float amount;
                        uniform float phase;
                        
                        vec4 applyEffect(vec2 sourceUv, vec4 base) {
                            float wave = sin((sourceUv.y + phase * 0.08) * max(1.0, density));
                            float line = 0.5 + 0.5 * wave;
                            float overlayAlpha = clamp(amount, 0.0, 1.0) * smoothstep(0.35, 1.0, line);
                            return vec4(
                                    base.rgb * (1.0 - overlayAlpha),
                                    base.a + (1.0 - base.a) * overlayAlpha
                            );
                        }
                        """));

        private static String source(String body) {
            return """
                    #version 150
                    
                    in vec2 uv;
                    out vec4 FragColor;
                    
                    uniform sampler2D SourceTexture;
                    uniform vec2 SourceSize;
                    uniform float SourceFlipY;
                    
                    vec2 normalizedSourceUv() {
                        vec2 sourceUv = uv * 0.5 + 0.5;
                        if (SourceFlipY > 0.5) {
                            sourceUv.y = 1.0 - sourceUv.y;
                        }
                        return clamp(sourceUv, vec2(0.0), vec2(1.0));
                    }
                    
                    vec2 textureUv(vec2 sourceUv) {
                        vec2 uvValue = clamp(sourceUv, vec2(0.0), vec2(1.0));
                        if (SourceFlipY > 0.5) {
                            uvValue.y = 1.0 - uvValue.y;
                        }
                        return uvValue;
                    }
                    
                    vec4 sampleSource(vec2 sourceUv) {
                        return texture(SourceTexture, textureUv(sourceUv));
                    }
                    
                    %s
                    
                    void main() {
                        vec2 sourceUv = normalizedSourceUv();
                        vec4 base = sampleSource(sourceUv);
                        FragColor = applyEffect(sourceUv, base);
                    }
                    """.formatted(body);
        }

        @Override
        public Optional<ShaderSource> load(ShaderHandle handle) {
            return Optional.ofNullable(loadOrNull(handle));
        }

        @Override
        public ShaderSource loadOrNull(ShaderHandle handle) {
            if (handle == null) return null;
            String fragment = SOURCES.get(handle.id());
            return fragment == null ? null : ShaderSource.fragment(handle.id(), fragment);
        }
    }
}
