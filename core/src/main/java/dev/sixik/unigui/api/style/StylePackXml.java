package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.animation.AnimationEasing;
import dev.sixik.unigui.api.animation.Easing;
import dev.sixik.unigui.api.animation.TransitionSpec;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.xaml.UiDiagnostic;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiParseException;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.XamlLoadException;

import java.util.*;

/**
 * XML codec for declarative {@link StylePack} resources.
 *
 * <p>Supports strict parsing for runtime and tolerant parsing for the editor. Strict methods
 * throw on diagnostics, whereas editor methods return a {@link StylePackResult} so the UI can
 * display a partially loaded pack together with the diagnostic list without losing data.</p>
 */
@AiDoc(
        summary = "XML parser and serializer for `StylePack` documents and standalone `<Style>` elements.",
        purpose = "Loads declarative style sheets, widget bindings, state overrides, and animation presets from XML and serializes `StylePack` back to XML.",
        useWhen = {
                "Parse a `<StylePack>` strictly for runtime via `parse` or tolerantly for editor tooling via `parseEditor`.",
                "Parse a standalone `<Style>` element via `parseStyle` or serialize a `StylePack` via `toXmlString`."
        },
        criticalRules = {
                "Use `parseEditor` when partial recovery and diagnostics are needed; `parse` throws `XamlLoadException` on any diagnostic.",
                "`parseStyle` only parses `<Setter>` and `<State>` properties and ignores `StyleDefinition`-level attributes and `<Event>` bindings.",
                "Only built-in `AnimationEasing` values are supported when serializing animations to XML."
        },
        related = {"StylePack", "StylePackResult", "StyleKeyRegistry", "Style"})
public final class StylePackXml {
    private StylePackXml() {
    }

    /**
     * Parses XML using the built-in property registry.
     *
     * @param xml StylePack XML document
     * @return loaded style pack
     */
    public static StylePack parse(String xml) {
        return parse(xml, StyleKeyRegistry.builtIns());
    }

    /**
     * Strictly parses XML using the specified property registry.
     *
     * @param xml      StylePack XML document
     * @param registry registry of known style properties
     * @return loaded style pack
     */
    public static StylePack parse(String xml, StyleKeyRegistry registry) {
        return parseEditor(xml, registry).throwIfDiagnostics().pack();
    }

    /**
     * Tolerantly parses XML for editor and hot-reload scenarios.
     *
     * @param xml StylePack XML document
     * @return loaded pack and collected diagnostics
     */
    public static StylePackResult parseEditor(String xml) {
        return parseEditor(xml, StyleKeyRegistry.builtIns());
    }

    /**
     * Tolerantly parses XML using the specified property registry.
     *
     * @param xml      StylePack XML document
     * @param registry registry of known style properties
     * @return loaded pack and collected diagnostics
     */
    public static StylePackResult parseEditor(String xml, StyleKeyRegistry registry) {
        StyleKeyRegistry effectiveRegistry = registry == null ? StyleKeyRegistry.builtIns() : registry;
        UiNode root;
        try {
            root = parseDocument(xml);
        } catch (XamlLoadException exception) {
            return new StylePackResult(StylePack.create("style-pack"), exception.diagnostics());
        }

        List<UiDiagnostic> diagnostics = new ArrayList<>();
        if (!root.type().local().equals("StylePack")) {
            diagnostics.add(diagnostic(root, "Expected root element <StylePack>, got <" + root.type().local() + ">."));
            return new StylePackResult(StylePack.create("style-pack"), diagnostics);
        }

        StylePack pack = StylePack.create(root.attributeText("id", "style-pack"));
        for (UiNode child : root.children()) {
            switch (child.type().local()) {
                case "Style" -> parseStyle(pack, child, effectiveRegistry, diagnostics);
                case "Binding" -> parseBinding(pack, child, diagnostics);
                case "Animation" -> parseAnimation(pack, child, diagnostics);
                default ->
                        diagnostics.add(diagnostic(child, "Unknown StylePack child <" + child.type().local() + ">."));
            }
        }
        return new StylePackResult(pack, diagnostics);
    }

    /**
     * Parses a single XML {@code <Style>} element using the built-in property registry.
     *
     * <p>Returns only declarative {@link Style} values: {@code <Setter>} and {@code <State>}.
     * Attributes such as {@code id}, {@code target}, {@code class}, {@code widgetId},
     * {@code renderer}, and child {@code <Event>} elements belong to {@link StyleDefinition} and are
     * not retained here. For the full pack format, use {@link StylePack#from(String)}.</p>
     *
     * @param xml XML with a {@code <Style>} root element
     * @return loaded style
     */
    public static Style parseStyle(String xml) {
        return parseStyle(xml, StyleKeyRegistry.builtIns());
    }

    /**
     * Parses a single XML {@code <Style>} element using the specified property registry.
     *
     * @param xml      XML with a {@code <Style>} root element
     * @param registry registry of known style properties
     * @return loaded style
     */
    public static Style parseStyle(String xml, StyleKeyRegistry registry) {
        StyleKeyRegistry effectiveRegistry = registry == null ? StyleKeyRegistry.builtIns() : registry;
        UiNode root = parseDocument(xml);
        List<UiDiagnostic> diagnostics = new ArrayList<>();
        if (!root.type().local().equals("Style")) {
            diagnostics.add(diagnostic(root, "Expected root element <Style>, got <" + root.type().local() + ">."));
            throw new XamlLoadException(diagnostics);
        }

        Style style = parseStyleValues(root, effectiveRegistry, diagnostics, null);
        if (!diagnostics.isEmpty()) {
            throw new XamlLoadException(diagnostics);
        }
        return style;
    }

    /**
     * Serializes a style pack back to XML.
     *
     * @param pack pack to serialize; {@code null} serializes as an empty pack
     * @return XML string
     */
    public static String toXmlString(StylePack pack) {
        return toXmlString(pack, StyleKeyRegistry.builtIns());
    }

    /** Serializes with the same property codecs used to load custom keys. */
    public static String toXmlString(StylePack pack, StyleKeyRegistry registry) {
        StylePack source = pack == null ? StylePack.create("style-pack") : pack;
        StringBuilder xml = new StringBuilder();
        xml.append("<StylePack id=\"").append(escape(source.id())).append("\">\n");
        for (StyleAnimationDefinition animation : source.animations().values()) {
            writeAnimation(xml, animation, 1);
        }

        Map<String, List<String>> targetsByStyle = targetsByStyle(source);
        for (StyleDefinition definition : source.styles().values()) {
            writeStyle(xml, definition, targetsByStyle.getOrDefault(definition.id(), List.of()), 1, registry);
        }

        for (Map.Entry<String, String> binding : source.widgetBindings().entrySet()) {
            List<String> targets = targetsByStyle.getOrDefault(binding.getValue(), List.of());
            if (!targets.isEmpty() && targets.get(0).equals(binding.getKey())) continue;
            indent(xml, 1)
                    .append("<Binding target=\"").append(escape(binding.getKey()))
                    .append("\" style=\"").append(escape(binding.getValue()))
                    .append("\" />\n");
        }
        xml.append("</StylePack>");
        return xml.toString();
    }

    private static void parseStyle(StylePack pack,
                                   UiNode element,
                                   StyleKeyRegistry registry,
                                   List<UiDiagnostic> diagnostics) {
        String id = element.attributeText("id", "").trim();
        if (id.isEmpty()) {
            diagnostics.add(diagnostic(element, "Style requires non-empty id attribute."));
            return;
        }

        Map<String, String> events = new LinkedHashMap<>();
        MutableStyle style = parseStyleValues(element, registry, diagnostics, events);

        String renderer = element.attributeText("renderer", "").trim();
        String target = element.attributeText("target", "").trim();
        String styleClass = element.attributeText("class", "").trim();
        String widgetId = element.attributeText("widgetId", "").trim();
        StyleDefinition definition = renderer.isEmpty()
                ? StyleDefinition.of(id, style)
                : StyleDefinition.custom(id, renderer, style);
        definition = definition.selector(new StyleSelector(target, styleClass, widgetId));
        for (Map.Entry<String, String> event : events.entrySet()) {
            definition = definition.eventAnimation(event.getKey(), event.getValue());
        }
        pack.put(definition);

        if (!target.isEmpty() && styleClass.isEmpty() && widgetId.isEmpty()) {
            pack.bind(target, id);
        }
    }

    private static MutableStyle parseStyleValues(UiNode element,
                                                 StyleKeyRegistry registry,
                                                 List<UiDiagnostic> diagnostics,
                                                 Map<String, String> events) {
        MutableStyle style = new MutableStyle();
        for (UiNode child : element.children()) {
            switch (child.type().local()) {
                case "Setter" -> parseSetter(style, WidgetState.NORMAL, child, registry, diagnostics);
                case "State" -> parseState(style, child, registry, diagnostics);
                case "Event" -> {
                    if (events != null) {
                        parseEvent(events, child, diagnostics);
                    }
                }
                default -> diagnostics.add(diagnostic(child, "Unknown Style child <" + child.type().local() + ">."));
            }
        }
        return style;
    }

    private static void parseBinding(StylePack pack, UiNode element, List<UiDiagnostic> diagnostics) {
        String target = element.attributeText("target", "").trim();
        String style = element.attributeText("style", "").trim();
        if (target.isEmpty()) {
            diagnostics.add(diagnostic(element, "Binding requires non-empty target attribute."));
        }
        if (style.isEmpty()) {
            diagnostics.add(diagnostic(element, "Binding requires non-empty style attribute."));
        }
        if (!target.isEmpty() && !style.isEmpty()) {
            pack.bind(target, style);
        }
    }

    private static void parseState(MutableStyle style,
                                   UiNode element,
                                   StyleKeyRegistry registry,
                                   List<UiDiagnostic> diagnostics) {
        String name = element.attributeText("name", "").trim();
        WidgetState state;
        try {
            state = WidgetState.valueOf(name);
        } catch (IllegalArgumentException invalid) {
            diagnostics.add(diagnostic(element, "Unknown widget state '" + name + "'."));
            return;
        }
        for (UiNode child : element.children()) {
            if (child.type().local().equals("Setter")) {
                parseSetter(style, state, child, registry, diagnostics);
            } else {
                diagnostics.add(diagnostic(child, "Unknown State child <" + child.type().local() + ">."));
            }
        }
    }

    private static void parseSetter(MutableStyle style,
                                    WidgetState state,
                                    UiNode element,
                                    StyleKeyRegistry registry,
                                    List<UiDiagnostic> diagnostics) {
        String property = element.attributeText("property", "").trim();
        String value = element.attributeText("value", "").trim();
        if (property.isEmpty()) {
            diagnostics.add(diagnostic(element, "Setter requires non-empty property attribute."));
            return;
        }
        if (value.isEmpty()) {
            diagnostics.add(diagnostic(element, "Setter '" + property + "' requires non-empty value attribute."));
            return;
        }

        StylePropertyDescriptor<?> descriptor = registry.descriptor(property).orElse(null);
        if (descriptor == null) {
            diagnostics.add(diagnostic(element, "Unknown style property '" + property + "'."));
            return;
        }
        try {
            putParsed(style, state, descriptor, value);
        } catch (RuntimeException exception) {
            diagnostics.add(diagnostic(element, "Invalid value for style property '" + property + "': " + exception.getMessage()));
        }
    }

    private static <T> void putParsed(MutableStyle style,
                                      WidgetState state,
                                      StylePropertyDescriptor<T> descriptor,
                                      String value) {
        style.put(descriptor.key(), state, descriptor.parse(value));
    }

    private static void parseEvent(Map<String, String> events,
                                   UiNode element,
                                   List<UiDiagnostic> diagnostics) {
        String name = element.attributeText("name", "").trim();
        String animation = element.attributeText("animation", "").trim();
        if (name.isEmpty()) {
            diagnostics.add(diagnostic(element, "Event requires non-empty name attribute."));
        }
        if (animation.isEmpty()) {
            diagnostics.add(diagnostic(element, "Event requires non-empty animation attribute."));
        }
        if (!name.isEmpty() && !animation.isEmpty()) {
            events.put(name, animation);
        }
    }

    private static void parseAnimation(StylePack pack,
                                       UiNode element,
                                       List<UiDiagnostic> diagnostics) {
        String id = element.attributeText("id", "").trim();
        if (id.isEmpty()) {
            diagnostics.add(diagnostic(element, "Animation requires non-empty id attribute."));
            return;
        }

        List<StylePropertyTween> tweens = new ArrayList<>();
        for (UiNode child : element.children()) {
            if (child.type().local().equals("Tween")) {
                StylePropertyTween tween = parseTween(child, diagnostics);
                if (tween != null) tweens.add(tween);
            } else {
                diagnostics.add(diagnostic(child, "Unknown Animation child <" + child.type().local() + ">."));
            }
        }
        pack.putAnimation(new StyleAnimationDefinition(id, tweens));
    }

    private static StylePropertyTween parseTween(UiNode element, List<UiDiagnostic> diagnostics) {
        String property = element.attributeText("property", "").trim();
        String to = element.attributeText("to", "").trim();
        if (property.isEmpty()) {
            diagnostics.add(diagnostic(element, "Tween requires non-empty property attribute."));
            return null;
        }
        if (to.isEmpty()) {
            diagnostics.add(diagnostic(element, "Tween '" + property + "' requires non-empty to attribute."));
            return null;
        }

        String from = element.attributeText("from", StylePropertyTween.CURRENT).trim();
        TransitionSpec transition = parseTransition(element, diagnostics);
        return new StylePropertyTween(property, from, to, transition);
    }

    private static TransitionSpec parseTransition(UiNode element, List<UiDiagnostic> diagnostics) {
        float duration = TransitionSpec.DEFAULT.durationSeconds();
        String durationText = element.attributeText("duration", "").trim();
        String durationMsText = element.attributeText("durationMs", "").trim();
        try {
            if (!durationText.isEmpty()) {
                duration = Float.parseFloat(durationText);
            } else if (!durationMsText.isEmpty()) {
                duration = Float.parseFloat(durationMsText) / 1000.0f;
            }
        } catch (NumberFormatException exception) {
            diagnostics.add(diagnostic(element, "Invalid Tween duration: " + exception.getMessage()));
        }

        Easing easing = TransitionSpec.DEFAULT.easing();
        String easingText = element.attributeText("easing", "").trim();
        if (!easingText.isEmpty()) {
            AnimationEasing parsed = parseEnum(AnimationEasing.class, easingText);
            if (parsed == null) {
                diagnostics.add(diagnostic(element, "Unknown easing '" + easingText + "'."));
            } else {
                easing = parsed;
            }
        }

        int repeat = 0;
        String repeatText = element.attributeText("repeat", "").trim();
        if (!repeatText.isEmpty()) {
            try {
                repeat = Integer.parseInt(repeatText);
            } catch (NumberFormatException exception) {
                diagnostics.add(diagnostic(element, "Invalid Tween repeat: " + exception.getMessage()));
            }
        }

        TransitionSpec transition = repeat < 0 ? new TransitionSpec(duration, easing).repeatForever() : new TransitionSpec(duration, easing).repeat(repeat);
        if (parseBoolean(element.attributeText("yoyo", "false"))) {
            transition = transition.yoyo();
        }
        return transition;
    }

    private static void writeAnimation(StringBuilder xml, StyleAnimationDefinition animation, int level) {
        indent(xml, level).append("<Animation id=\"").append(escape(animation.id())).append("\">\n");
        for (StylePropertyTween tween : animation.tweens()) {
            indent(xml, level + 1)
                    .append("<Tween property=\"").append(escape(tween.propertyName()))
                    .append("\" from=\"").append(escape(tween.fromValue()))
                    .append("\" to=\"").append(escape(tween.toValue()))
                    .append("\" duration=\"").append(formatFloat(tween.transition().durationSeconds()))
                    .append("\" easing=\"").append(builtInEasingName(tween.transition().easing())).append("\"");
            if (tween.transition().repeatCount() != 0) {
                xml.append(" repeat=\"").append(tween.transition().repeatCount()).append("\"");
            }
            if (tween.transition().autoReverse()) {
                xml.append(" yoyo=\"true\"");
            }
            xml.append(" />\n");
        }
        indent(xml, level).append("</Animation>\n");
    }

    private static void writeStyle(StringBuilder xml, StyleDefinition definition, List<String> targets, int level, StyleKeyRegistry registry) {
        indent(xml, level).append("<Style id=\"").append(escape(definition.id())).append("\"");
        String target = definition.selector().target().isEmpty()
                ? targets.isEmpty() ? "" : targets.get(0)
                : definition.selector().target();
        if (!target.isEmpty()) {
            xml.append(" target=\"").append(escape(target)).append("\"");
        }
        if (!definition.selector().styleClass().isEmpty()) {
            xml.append(" class=\"").append(escape(definition.selector().styleClass())).append("\"");
        }
        if (!definition.selector().widgetId().isEmpty()) {
            xml.append(" widgetId=\"").append(escape(definition.selector().widgetId())).append("\"");
        }
        Map<WidgetState, Map<StyleKey<?>, Object>> values = definition.style().values();
        Map<StyleKey<?>, Object> normal = values.getOrDefault(WidgetState.NORMAL, Map.of());
        Object renderer = normal.getOrDefault(StyleKeys.RENDERER, definition.rendererId());
        if (!(renderer instanceof String id)) {
            throw new IllegalArgumentException("Style '" + definition.id() + "' needs a renderer id for XML export");
        }
        if (!id.isEmpty()) {
            xml.append(" renderer=\"").append(escape(id)).append("\"");
        }
        xml.append(">\n");
        writeSetters(xml, normal, WidgetState.NORMAL, level + 1, registry);
        for (WidgetState state : WidgetState.values()) {
            if (state == WidgetState.NORMAL) continue;
            Map<StyleKey<?>, Object> stateValues = values.get(state);
            if (stateValues == null || stateValues.isEmpty()) continue;
            indent(xml, level + 1).append("<State name=\"").append(state.name()).append("\">\n");
            writeSetters(xml, stateValues, state, level + 2, registry);
            indent(xml, level + 1).append("</State>\n");
        }
        for (Map.Entry<String, String> event : definition.eventAnimations().entrySet()) {
            indent(xml, level + 1)
                    .append("<Event name=\"").append(escape(event.getKey()))
                    .append("\" animation=\"").append(escape(event.getValue()))
                    .append("\" />\n");
        }
        indent(xml, level).append("</Style>\n");
    }

    private static void writeSetters(StringBuilder xml,
                                     Map<StyleKey<?>, Object> values,
                                     WidgetState state,
                                     int level, StyleKeyRegistry registry) {
        List<Map.Entry<StyleKey<?>, Object>> entries = new ArrayList<>(values.entrySet());
        entries.sort(Comparator.comparing(entry -> entry.getKey().id()));
        for (Map.Entry<StyleKey<?>, Object> entry : entries) {
            if (state == WidgetState.NORMAL && StyleKeys.RENDERER.equals(entry.getKey())) continue;
            StylePropertyDescriptor<?> descriptor = registry.descriptor(entry.getKey()).orElseThrow(() ->
                    new IllegalArgumentException("No XML codec for style property '" + entry.getKey().id()
                            + "' in state " + state));
            String value = descriptor.format(entry.getValue());
            indent(xml, level)
                    .append("<Setter property=\"").append(escape(entry.getKey().id()))
                    .append("\" value=\"").append(escape(value))
                    .append("\" />\n");
        }
    }

    private static Map<String, List<String>> targetsByStyle(StylePack pack) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, String> binding : pack.widgetBindings().entrySet()) {
            result.computeIfAbsent(binding.getValue(), ignored -> new ArrayList<>()).add(binding.getKey());
        }
        return result;
    }

    private static <E extends Enum<E>> E parseEnum(Class<E> type, String value) {
        if (value == null || value.isBlank()) return null;
        String normalized = value.trim()
                .replace('-', '_')
                .replace('.', '_')
                .toUpperCase(Locale.ROOT);
        try {
            return Enum.valueOf(type, normalized);
        } catch (IllegalArgumentException ignored) {
            return null;
        }
    }

    private static boolean parseBoolean(String value) {
        if (value == null) return false;
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.equals("true") || normalized.equals("1") || normalized.equals("yes") || normalized.equals("y");
    }

    private static String builtInEasingName(Easing easing) {
        if (easing instanceof AnimationEasing builtIn) return builtIn.name();
        throw new IllegalArgumentException(
                "StylePack XML supports only built-in AnimationEasing values. "
                        + "Custom easing requires a named easing registry.");
    }

    private static String formatFloat(float value) {
        if (!Float.isFinite(value)) return "0";
        String text = Float.toString(value);
        return text.endsWith(".0") ? text.substring(0, text.length() - 2) : text;
    }

    /**
     * Parses XML text into a markup node tree; syntax errors are converted to {@link XamlLoadException}.
     */
    private static UiNode parseDocument(String xml) {
        if (xml == null || xml.isBlank()) throw new XamlLoadException("Style XML must not be blank.");
        try {
            return XamlFormat.INSTANCE.read(xml).root();
        } catch (UiParseException failure) {
            throw new XamlLoadException("Cannot parse style XML: " + failure.reason(), failure.location(), failure);
        }
    }

    private static UiDiagnostic diagnostic(UiNode element, String message) {
        return new UiDiagnostic(message, element.location());
    }

    private static String escape(String value) {
        if (value == null || value.isEmpty()) return "";
        return value.replace("&", "&amp;")
                .replace("\"", "&quot;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    private static StringBuilder indent(StringBuilder builder, int level) {
        for (int i = 0; i < level; i++) {
            builder.append("    ");
        }
        return builder;
    }
}
