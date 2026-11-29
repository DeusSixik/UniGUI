package dev.sixik.unigui.api.text;

import dev.sixik.unigui.api.docs.*;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;

/**
 * Global registry of string inline-content markers and their parser.
 *
 * <p>A marker has the form {@code {type:argument}} or {@code {type:argument@size}}:</p>
 * <ul>
 *     <li>{@code type} — name of a registered {@link InlineMarkerHandler} (case-insensitive);</li>
 *     <li>{@code argument} — everything after the first {@code :}; may itself contain {@code :};</li>
 *     <li>{@code size} — optional size, see {@link InlineSize#parse(String)}. When omitted, 1em
 *     is used so the icon matches the text size and scales with it.</li>
 * </ul>
 *
 * <p>{@code {{} produces a literal {@code {}. A marker with an unknown type or one that the handler
 * cannot resolve stays as literal text.</p>
 *
 * <p>Handlers registered here work everywhere a string passes through {@link RichText#resolve(String)}:
 * {@code label.text(...)}, tooltips, XAML, and menu items. A scope pushed via
 * {@link InlineContentResolvers#push(InlineContentResolver)} can still override resolution
 * completely; {@link InlineContentResolvers#textureMarkers(InlineTextureResolver)} resolvers check
 * their own types first and delegate the rest to the global registry.</p>
 *
 * <pre>{@code
 * InlineMarkers.register("key", (argument, size) -> {
 *     TextureHandle icon = KeyIcons.forBinding(argument);
 *     return icon == null ? null
 *             : InlineContentSpan.sized("key:" + argument, size, InlineContentRenderer.texture(icon))
 *                     .withAlignment(InlineContentAlignment.BASELINE)
 *                     .withMargins(1.0f, 1.0f);
 * });
 *
 * new Label("Hold {key:key.attack} to move across the field.");
 * }</pre>
 */
@AiDoc(
        summary = "Global registry of {type:argument@size} inline markers and the parser that expands them into RichText.",
        purpose = "Makes string markers (icons, key bindings, items) resolve everywhere RichText.resolve is used, not only during XAML loading.",
        useWhen = {
                "Adding a new marker type such as {key:...} or {item:...} for labels, tooltips and XAML text.",
                "Parsing marker strings with a custom set of handlers."
        },
        criticalRules = {
                "Handlers are global and thread-safe to register; register them once during mod/client init.",
                "Unknown or unresolved markers stay literal text; '{{' escapes a literal '{'.",
                "A marker without @size is 1em: it follows the surrounding text size."
        },
        related = {"InlineMarkerHandler", "InlineSize", "InlineContentResolvers", "RichText"}
)
@WikiPage(
        title = "<key:inline.markers.title>",
        slug = "inline-markers",
        category = "<key:rich.text.category>",
        summary = "<key:inline.markers.summary>",
        order = 15)
@WikiSection(
        title = "<key:inline.markers.section.syntax.title>",
        markdown = "<key:inline.markers.section.syntax.body>",
        order = 10)
@WikiSection(
        title = "<key:inline.markers.section.register.title>",
        markdown = "<key:inline.markers.section.register.body>",
        order = 20)
@WikiSection(
        title = "<key:inline.markers.section.size.title>",
        markdown = "<key:inline.markers.section.size.body>",
        order = 30)
@WikiSection(
        title = "<key:inline.markers.section.layout.title>",
        markdown = "<key:inline.markers.section.layout.body>",
        order = 40)
@WikiSection(
        title = "<key:inline.markers.section.scopes.title>",
        markdown = "<key:inline.markers.section.scopes.body>",
        order = 50)
@WikiSection(
        title = "<key:inline.markers.section.debug.title>",
        markdown = "<key:inline.markers.section.debug.body>",
        order = 60)
@WikiExample(
        title = "<key:inline.markers.example.key.title>",
        code = "<key:inline.markers.example.key.code>",
        order = 10)
@WikiExample(
        title = "<key:inline.markers.example.debug.title>",
        code = "<key:inline.markers.example.debug.code>",
        order = 20)
public final class InlineMarkers {
    private static final Map<String, InlineMarkerHandler> GLOBAL = new ConcurrentHashMap<>();
    private static volatile UnresolvedListener unresolvedListener;
    private static final InlineContentResolver GLOBAL_RESOLVER = text -> parse(text, InlineMarkers::handler, InlineSize.DEFAULT);

    private InlineMarkers() {
    }

    /**
     * Registers a marker type handler globally.
     *
     * @param type    type name, e.g. {@code "key"}
     * @param handler handler; {@code null} unregisters the type
     * @return previous handler, or {@code null}
     */
    @WikiMethod(
            title = "<key:inline.markers.method.register.title>",
            summary = "<key:inline.markers.method.register.summary>",
            order = 10)
    @WikiReturn("<key:inline.markers.method.register.return>")
    public static InlineMarkerHandler register(
            @WikiParameter(name = "type", description = "<key:inline.markers.method.register.type>") String type,
            @WikiParameter(name = "handler", description = "<key:inline.markers.method.register.handler>") InlineMarkerHandler handler) {
        String key = normalizeType(type);
        if (key.isEmpty()) throw new IllegalArgumentException("Inline marker type must not be blank");
        return handler == null ? GLOBAL.remove(key) : GLOBAL.put(key, handler);
    }

    /**
     * Removes a type handler.
     *
     * @param type type name
     * @return removed handler, or {@code null}
     */
    @WikiMethod(
            title = "<key:inline.markers.method.unregister.title>",
            summary = "<key:inline.markers.method.unregister.summary>",
            order = 20)
    @WikiReturn("<key:inline.markers.method.unregister.return>")
    public static InlineMarkerHandler unregister(
            @WikiParameter(name = "type", description = "<key:inline.markers.method.unregister.type>") String type) {
        return GLOBAL.remove(normalizeType(type));
    }

    /**
     * @param type type name
     * @return global handler, or {@code null}
     */
    public static InlineMarkerHandler handler(String type) {
        return GLOBAL.get(normalizeType(type));
    }

    /**
     * @return {@code true} if no types are registered globally
     */
    public static boolean isEmpty() {
        return GLOBAL.isEmpty();
    }

    /**
     * Resolver backed solely by the global registry.
     *
     * @return resolver; if the registry is empty, strings remain plain text
     */
    public static InlineContentResolver resolver() {
        return GLOBAL_RESOLVER;
    }

    /**
     * Resolver with local handlers checked before the global registry.
     *
     * @param local       handlers checked first; keys are type names
     * @param defaultSize marker size when {@code @size} is omitted
     * @return resolver
     */
    @WikiMethod(
            title = "<key:inline.markers.method.resolver_local.title>",
            summary = "<key:inline.markers.method.resolver_local.summary>",
            order = 30)
    @WikiReturn("<key:inline.markers.method.resolver_local.return>")
    public static InlineContentResolver resolver(
            @WikiParameter(name = "local", description = "<key:inline.markers.method.resolver_local.local>") Map<String, InlineMarkerHandler> local,
            @WikiParameter(name = "defaultSize", description = "<key:inline.markers.method.resolver_local.defaultSize>") InlineSize defaultSize) {
        Map<String, InlineMarkerHandler> normalized = new ConcurrentHashMap<>();
        if (local != null) {
            local.forEach((type, handler) -> {
                String key = normalizeType(type);
                if (!key.isEmpty() && handler != null) normalized.put(key, handler);
            });
        }
        InlineSize size = defaultSize == null ? InlineSize.DEFAULT : defaultSize;
        return text -> parse(text, type -> {
            InlineMarkerHandler handler = normalized.get(type);
            return handler != null ? handler : GLOBAL.get(type);
        }, size);
    }

    /**
     * Parses markers in a string.
     *
     * @param text        source string
     * @param lookup      handler lookup by normalized (lowercase) type name
     * @param defaultSize marker size when {@code @size} is omitted
     * @return rich text; strings without {@code {} are returned as plain text without extra parsing allocations
     */
    @WikiMethod(
            title = "<key:inline.markers.method.parse.title>",
            summary = "<key:inline.markers.method.parse.summary>",
            order = 40)
    @WikiReturn("<key:inline.markers.method.parse.return>")
    public static RichText parse(
            @WikiParameter(name = "text", description = "<key:inline.markers.method.parse.text>") String text,
            @WikiParameter(name = "lookup", description = "<key:inline.markers.method.parse.lookup>") Function<String, InlineMarkerHandler> lookup,
            @WikiParameter(name = "defaultSize", description = "<key:inline.markers.method.parse.defaultSize>") InlineSize defaultSize) {
        String source = text == null ? "" : text;
        if (source.indexOf('{') < 0 || lookup == null) return RichText.plain(source);
        InlineSize fallbackSize = defaultSize == null ? InlineSize.DEFAULT : defaultSize;
        RichText.Builder builder = RichText.builder();
        StringBuilder literal = new StringBuilder();
        int cursor = 0;
        int length = source.length();
        while (cursor < length) {
            int open = source.indexOf('{', cursor);
            if (open < 0) {
                literal.append(source, cursor, length);
                break;
            }
            literal.append(source, cursor, open);
            // A doubled opening brace escapes the marker and emits a literal '{'.
            if (open + 1 < length && source.charAt(open + 1) == '{') {
                literal.append('{');
                cursor = open + 2;
                continue;
            }
            int close = source.indexOf('}', open + 1);
            if (close < 0) {
                literal.append(source, open, length);
                break;
            }
            InlineContentSpan span = resolveMarker(source.substring(open + 1, close), lookup, fallbackSize);
            if (span == null) {
                // Unknown or unresolved markers stay literal text: safer for XML and debug UI.
                literal.append(source, open, close + 1);
            } else {
                flush(builder, literal);
                builder.appendInline(span);
            }
            cursor = close + 1;
        }
        flush(builder, literal);
        return builder.build();
    }

    private static InlineContentSpan resolveMarker(String marker, Function<String, InlineMarkerHandler> lookup,
                                                   InlineSize defaultSize) {
        int separator = marker.indexOf(':');
        if (separator <= 0) return null;
        InlineMarkerHandler handler = lookup.apply(normalizeType(marker.substring(0, separator)));
        if (handler == null) {
            report(marker, UnresolvedReason.UNKNOWN_TYPE, null);
            return null;
        }

        String argument = marker.substring(separator + 1).trim();
        InlineSize size = defaultSize;
        int sizeSeparator = argument.lastIndexOf('@');
        if (sizeSeparator >= 0) {
            InlineSize parsed = InlineSize.parse(argument.substring(sizeSeparator + 1));
            // An invalid suffix is treated as part of the argument so ids like "mod:item@meta" do not break.
            if (parsed != null) {
                size = parsed;
                argument = argument.substring(0, sizeSeparator).trim();
            }
        }
        if (argument.isEmpty()) {
            report(marker, UnresolvedReason.EMPTY_ARGUMENT, null);
            return null;
        }
        try {
            InlineContentSpan span = handler.create(argument, size);
            if (span == null) report(marker, UnresolvedReason.HANDLER_RETURNED_NULL, null);
            return span;
        } catch (RuntimeException failure) {
            // Handler failures must not break label creation: keep the marker as literal text.
            report(marker, UnresolvedReason.HANDLER_FAILED, failure);
            return null;
        }
    }

    /**
     * Installs a listener for unresolved markers — useful for debugging typos in type names and
     * missing assets. The listener is invoked on the thread performing text resolution.
     *
     * @param listener listener, or {@code null} to disable
     */
    @WikiMethod(
            title = "<key:inline.markers.method.unresolved_listener.title>",
            summary = "<key:inline.markers.method.unresolved_listener.summary>",
            order = 50)
    public static void unresolvedListener(
            @WikiParameter(name = "listener", description = "<key:inline.markers.method.unresolved_listener.listener>") UnresolvedListener listener) {
        unresolvedListener = listener;
    }

    private static void report(String marker, UnresolvedReason reason, Throwable failure) {
        UnresolvedListener listener = unresolvedListener;
        if (listener == null) return;
        try {
            listener.unresolved("{" + marker + "}", reason, failure);
        } catch (RuntimeException ignored) {
            // The debug hook must not affect parsing.
        }
    }

    private static void flush(RichText.Builder builder, StringBuilder literal) {
        if (literal.isEmpty()) return;
        builder.append(literal.toString());
        literal.setLength(0);
    }

    private static String normalizeType(String type) {
        return type == null ? "" : type.trim().toLowerCase(Locale.ROOT);
    }

    /**
     * Reason why a marker remained literal text.
     */
    public enum UnresolvedReason {
        /**
         * Marker type is not registered.
         */
        UNKNOWN_TYPE,
        /**
         * No argument follows {@code type:}.
         */
        EMPTY_ARGUMENT,
        /**
         * Handler returned {@code null}, e.g. asset not found.
         */
        HANDLER_RETURNED_NULL,
        /**
         * Handler threw an exception.
         */
        HANDLER_FAILED
    }

    /**
     * Listener for markers that remained literal text.
     */
    @FunctionalInterface
    public interface UnresolvedListener {
        /**
         * @param marker  original marker including curly braces
         * @param reason  failure reason
         * @param failure exception thrown by the handler, or {@code null}
         */
        void unresolved(String marker, UnresolvedReason reason, Throwable failure);
    }
}
