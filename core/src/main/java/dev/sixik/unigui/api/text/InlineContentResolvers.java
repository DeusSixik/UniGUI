package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.AiDoc;

import java.util.Map;

/**
 * Facade for plugging in string-to-rich-text resolvers.
 *
 * <p>Base widgets do not need to know marker syntax. Instead, {@link RichText#resolve(String)}
 * delegates to the resolver active in the current thread-local scope. A screen, XML loader, or
 * mod can temporarily install a resolver via {@link #push(InlineContentResolver)}, construct the
 * desired widgets, and automatically restore the previous resolver afterward.</p>
 *
 * <p>Outside of a scope, the global {@link InlineMarkers} registry is used: markers of registered
 * types are parsed everywhere. To temporarily disable parsing, use {@code push(plain())}.</p>
 *
 * <p>The built-in {@link #textureMarkers(InlineTextureResolver)} helper supports a simple
 * demo/runtime format:</p>
 *
 * <ul>
 *     <li>{@code {icon:path/to/texture.png}}</li>
 *     <li>{@code {texture:path/to/texture.png@12}}</li>
 *     <li>{@code {icon:path/to/texture.png@12x8}}</li>
 * </ul>
 *
 * <p>Custom marker types (item icons, key bindings, SDM shop assets) are registered in
 * {@link InlineMarkers}; texture resolvers created here forward unknown types to the global registry.</p>
 */
@AiDoc(
        summary = "Global registry and scope management for active InlineContentResolver instances.",
        purpose = "Provides thread-local or global resolver scopes for string marker expansion.",
        useWhen = {"Configuring or invoking the active inline content resolver."},
        related = {"InlineContentResolver", "RichText"}
)
public final class InlineContentResolvers {
    private static final ThreadLocal<InlineContentResolver> CURRENT = new ThreadLocal<>();

    private InlineContentResolvers() {
    }

    /**
     * @return resolver without inline parsing
     */
    public static InlineContentResolver plain() {
        return InlineContentResolver.PLAIN;
    }

    /**
     * Returns the resolver active in the current scope.
     *
     * @return the current scope's resolver, otherwise the global {@link InlineMarkers#resolver()}
     * if any types are registered, otherwise {@link InlineContentResolver#PLAIN}
     */
    public static InlineContentResolver current() {
        InlineContentResolver resolver = CURRENT.get();
        if (resolver != null) return resolver;
        return InlineMarkers.isEmpty() ? InlineContentResolver.PLAIN : InlineMarkers.resolver();
    }

    /**
     * Parses a string using the current resolver.
     *
     * @param text source string
     * @return rich text produced by the current resolver
     */
    public static RichText resolve(String text) {
        return current().resolve(text);
    }

    /**
     * Activates a resolver until the returned scope is closed.
     *
     * @param resolver new resolver, or {@code null} to temporarily disable parsing (including the global registry)
     * @return scope that restores the previous resolver on close
     */
    public static InlineContentResolverScope push(InlineContentResolver resolver) {
        InlineContentResolver previous = CURRENT.get();
        CURRENT.set(resolver == null ? InlineContentResolver.PLAIN : resolver);
        return new InlineContentResolverScope(previous);
    }

    static void restore(InlineContentResolver previous) {
        if (previous == null) {
            CURRENT.remove();
        } else {
            CURRENT.set(previous);
        }
    }

    /**
     * Creates a resolver for {@code {icon:id}} and {@code {texture:id}} markers.
     *
     * <p>An icon without {@code @size} defaults to 1em and scales with the text. Icons are not
     * tinted by the text color. Markers of other types are delegated to the global {@link InlineMarkers}.</p>
     *
     * @param textureResolver texture handle provider
     * @return resolver with default icon sizing
     */
    public static InlineContentResolver textureMarkers(InlineTextureResolver textureResolver) {
        return textureMarkers(textureResolver, InlineSize.DEFAULT, false);
    }

    /**
     * Creates a resolver for texture markers with the specified default size.
     *
     * <p>The size can be overridden directly in a marker via {@code @N} or {@code @WxH}. If the
     * texture resolver returns {@code null}, the marker remains literal text so a missing asset
     * does not break the entire label.</p>
     *
     * @param textureResolver texture handle provider
     * @param defaultSize     default icon size in UI pixels (absolute, does not follow text size)
     * @return resolver for string markers
     */
    public static InlineContentResolver textureMarkers(InlineTextureResolver textureResolver, float defaultSize) {
        InlineSize size = Float.isFinite(defaultSize) && defaultSize > 0.0f
                ? InlineSize.pixels(defaultSize, defaultSize)
                : InlineSize.DEFAULT;
        return textureMarkers(textureResolver, size, false);
    }

    /**
     * Creates a resolver for {@code {icon:id}} and {@code {texture:id}} with full configuration.
     *
     * @param textureResolver texture handle provider
     * @param defaultSize     marker size when {@code @size} is omitted; {@code null} means 1em
     * @param tint            {@code true} to tint icons with the text color
     * @return resolver for string markers
     */
    public static InlineContentResolver textureMarkers(InlineTextureResolver textureResolver, InlineSize defaultSize,
                                                       boolean tint) {
        return InlineMarkers.resolver(Map.of(
                "icon", InlineMarkerHandler.textures("icon", textureResolver, tint),
                "texture", InlineMarkerHandler.textures("texture", textureResolver, tint)), defaultSize);
    }
}
