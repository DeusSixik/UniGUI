package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.InlineContentRenderer;
import dev.sixik.unigui.api.text.InlineContentSpan;
import dev.sixik.unigui.api.text.RichTextSpan;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.format.MarkupExtensions;
import dev.sixik.unigui.xaml.load.XamlTextureResolver;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.widgets.display.TextWidget;
import dev.sixik.unigui.widgets.interaction.ButtonBase;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Function;

/** Фрагменты подписи в документе. Идентификаторы шрифтов разрешаются только при создании виджета. */
public record TextRuns(List<Run> runs) {
    public static final String MEMBER = "RichText";

    /** Отсутствующие параметры берутся из оформления виджета. */
    public record Style(String font, Float size, String color) {
        public static final Style INHERIT = new Style(null, null, null);

        public Style {
            if (font != null && font.isBlank()) throw new IllegalArgumentException("Run font cannot be blank.");
            if (size != null && (!Float.isFinite(size) || size < 1))
                throw new IllegalArgumentException("Run fontSize must be at least 1.");
            if (color != null) MutableColor.fromHex(color);
        }
    }

    /** Для вставки хранится исходное выражение. В поле редактирования оно занимает один неделимый диапазон. */
    public record Run(String text, Style style, UiValue.Extension source) {
        public Run(String text, Style style) { this(text, style, null); }

        public Run {
            if (source != null) {
                String kind = source.name().local();
                if (!source.name().namespace().isEmpty() || !Set.of("Binding", "Param", "Var", "Translate", "Icon").contains(kind))
                    throw new IllegalArgumentException("Unsupported Run expression '" + source.name().qualified() + "'.");
                boolean binding = kind.equals("Binding");
                if (source.positional().size() > 1 || !binding && !source.named().isEmpty()
                        || binding && (!Set.of("Path", "Mode").containsAll(source.named().keySet())
                        || source.named().containsKey("Path") && !source.positional().isEmpty()))
                    throw new IllegalArgumentException("Invalid " + kind + " arguments in Run.");
                if (source.named().containsKey("Mode") && (!(source.named().get("Mode") instanceof UiValue.Literal mode)
                        || !(mode.text().equalsIgnoreCase("OneTime") || mode.text().equalsIgnoreCase("OneWay"))))
                    throw new IllegalArgumentException("Run bindings support only OneWay and OneTime.");
                if (!(source.argument("Path", 0) instanceof UiValue.Literal key) || key.text().isBlank())
                    throw new IllegalArgumentException(kind + " requires a name.");
                text = MarkupExtensions.write(source);
            }
        }

        public String kind() { return source == null ? "" : source.name().local(); }

        public String key() {
            return source == null ? "" : ((UiValue.Literal) source.argument("Path", 0)).text().trim();
        }

        public boolean dynamic() { return source != null && !kind().equals("Icon") && !kind().equals("Translate"); }

        /** Собирает один фрагмент. Иконка без явного размера следует размеру шрифта. */
        public RichTextSpan span(Function<String, FontFace> fonts, XamlTextureResolver textures, String value) {
            float size = style.size == null ? TextRun.DEFAULT_PIXEL_SIZE : style.size;
            var color = style.color == null ? null : MutableColor.fromHex(style.color);
            if (kind().equals("Icon")) {
                var texture = textures.resolve(key(), 16, 16, TextureOptions.defaults());
                if (texture == null) throw new IllegalArgumentException("Missing icon '" + key() + "'");
                InlineContentRenderer renderer = color == null ? InlineContentRenderer.texture(texture) : (draw, ctx) -> {
                    var paint = ctx.untintedPaint();
                    paint.color().set(color.r(), color.g(), color.b(), color.a() * paint.color().a());
                    draw.texture(texture, ctx.x(), ctx.y(), ctx.width(), ctx.height(), paint);
                };
                return style.size == null ? InlineContentSpan.em(key(), 1, 1, size, renderer)
                        : InlineContentSpan.of(key(), size, size, renderer);
            }
            String content = kind().equals("Translate") ? GameAssets.current().translate(key()) : dynamic() ? value : text;
            return new TextRun(content, style.font == null ? null : fonts.apply(style.font), size, color,
                    null, 0, null, style.size != null);
        }
    }

    public TextRuns {
        List<Run> result = new ArrayList<>();
        for (Run run : runs) {
            if (run.text.isEmpty()) continue;
            int last = result.size() - 1;
            if (last >= 0 && run.source == null && result.get(last).source == null && result.get(last).style.equals(run.style)) {
                result.set(last, new Run(result.get(last).text + run.text, run.style));
            } else result.add(run);
        }
        runs = List.copyOf(result);
    }

    public static boolean supported(Class<?> type) {
        return TextWidget.class.isAssignableFrom(type) || ButtonBase.class.isAssignableFrom(type);
    }

    public static UiProperty property(UiNode node) {
        for (var property : node.properties()) {
            if (property.name().local().equals(MEMBER) && property.value() instanceof UiValue.Elements) return property;
        }
        return null;
    }

    public static TextRuns plain(String text) {
        return new TextRuns(List.of(new Run(text, Style.INHERIT)));
    }

    public String text() {
        var text = new StringBuilder();
        for (Run run : runs) text.append(run.text);
        return text.toString();
    }

    public boolean formatted() {
        return runs.stream().anyMatch(run -> run.source != null || !run.style.equals(Style.INHERIT));
    }

    /** У обычного текста и RichText один получатель. Две записи одновременно неоднозначны. */
    public static TextRuns parse(UiNode node, UiProperty rich) {
        if (!node.text().isBlank() || node.properties().stream().anyMatch(p -> p.name().local().equalsIgnoreCase("text")))
            throw new IllegalArgumentException("RichText cannot be combined with text or a text binding.");
        if (!(rich.value() instanceof UiValue.Elements elements))
            throw new IllegalArgumentException("RichText requires Run elements.");
        List<Run> runs = new ArrayList<>();
        for (var item : elements.content()) {
            if (item instanceof UiContent.Comment || item instanceof UiContent.Text t && t.value().isBlank()) continue;
            if (!(item instanceof UiNode run) || !run.type().local().equals("Run") || !run.content().isEmpty())
                throw new IllegalArgumentException("RichText expects <Run text=\"…\"/>.");
            for (var attribute : run.properties()) {
                if (attribute.owner() != null || !Set.of("text", "font", "fontSize", "color").contains(attribute.name().local()))
                    throw new IllegalArgumentException("Unknown Run property '" + attribute.displayName() + "'.");
                if (!(attribute.value() instanceof UiValue.Literal)
                        && !(attribute.name().local().equals("text") && attribute.value() instanceof UiValue.Extension))
                    throw new IllegalArgumentException("Run." + attribute.displayName() + " requires a literal value.");
            }
            var value = run.property("text").orElseThrow(() -> new IllegalArgumentException("Run requires text.")).value();
            String size = literal(run, "fontSize");
            var style = new Style(literal(run, "font"), size == null ? null : Float.valueOf(size), literal(run, "color"));
            runs.add(value instanceof UiValue.Extension use ? new Run("", style, use)
                    : new Run(((UiValue.Literal) value).text(), style));
        }
        if (runs.isEmpty()) throw new IllegalArgumentException("RichText requires at least one Run.");
        return new TextRuns(runs);
    }

    private static String literal(UiNode node, String key) {
        return node.property(key).map(p -> ((UiValue.Literal) p.value()).text()).orElse(null);
    }

    public UiValue.Elements elements() {
        List<UiContent> content = new ArrayList<>();
        for (Run run : runs) {
            var node = new UiNode(UiName.of("Run")).set(UiProperty.attribute(UiName.of("text"),
                    run.source == null ? new UiValue.Literal(run.text) : run.source));
            if (run.style.font != null) node.set("font", run.style.font);
            if (run.style.size != null) node.set("fontSize", dev.sixik.unigui.xaml.schema.Converters.FLOAT.format(run.style.size));
            if (run.style.color != null) node.set("color", run.style.color);
            content.add(node);
        }
        return new UiValue.Elements(content);
    }

    /** Снимок сохраняет только собственные настройки фрагментов, без значений темы и виджета. */
    public static TextRuns snapshot(RichText text) {
        List<Run> runs = new ArrayList<>();
        for (TextRun run : text.textRuns()) {
            runs.add(new Run(run.text(), new Style(run.font() == null ? null : run.font().id(),
                    run.explicitSize() || run.pixelSize() != TextRun.DEFAULT_PIXEL_SIZE ? run.pixelSize() : null,
                    run.color() == null ? null : dev.sixik.unigui.xaml.schema.Converters.COLOR.format(run.color()))));
        }
        return new TextRuns(runs);
    }

    /** Сохраняет отличие явного размера 9 от унаследованного стандартного размера. */
    public RichText resolve(Function<String, FontFace> fonts) {
        return resolve(fonts, XamlTextureResolver.DEFAULT, Run::text);
    }

    /** Предпросмотр со значениями источников без подписки на их изменения. */
    public RichText resolve(Function<String, FontFace> fonts, XamlTextureResolver textures, Function<Run, String> sample) {
        List<RichTextSpan> content = new ArrayList<>();
        for (Run run : runs) content.add(run.span(fonts, textures, run.dynamic() ? sample.apply(run) : run.text));
        return RichText.ofSpans(content);
    }
}
