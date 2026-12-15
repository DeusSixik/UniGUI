package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.dnd.DragPayload;
import dev.sixik.unigui.widgets.dnd.DropController;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.graph.NodeGraphItem;
import dev.sixik.unigui.widgets.graph.NodePalette;
import dev.sixik.unigui.widgets.graph.node.NodeType;
import dev.sixik.unigui.widgets.graph.node.NodeTypeRegistry;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.xaml.component.Components;
import dev.sixik.unigui.xaml.component.Library;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.component.WidgetMembers;
import dev.sixik.unigui.xaml.schema.TypeInfo;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

/**
 * Выбор типа данных, как у переменной в Unreal: кнопка с цветным значком открывает дерево типов с поиском, вторая
 * кнопка выбирает, одно это значение, список, множество или словарь; у словаря отдельно выбирается тип значения.
 *
 * <p>Структуру или виджет проекта можно бросить на поле из обозревателя файлов — тип подставится сразу. Кнопки получают
 * идентификаторы {@code <id>.Element}, {@code <id>.Container} и {@code <id>.Value}.</p>
 */
final class TypePicker extends LinearBox {
    /**
     * Тип данных перетаскивания: в {@link DragPayload#data} лежит запись типа, например {@code struct:Item}.
     */
    static final String PAYLOAD_TYPE = "unigui.type";
    /**
     * Что принимают поля типа.
     */
    static final String ACCEPTED = PAYLOAD_TYPE + " " + PalettePanel.PAYLOAD_TYPE;

    private static final List<String> KINDS = List.of("", "list", "set", "map");
    private static final String STRUCTURE = "Structure";
    private static final String STRUCT = "struct:";
    private static final String WIDGET = "component:";
    private static final int ROWS = 14;
    private static final int MIN_ROWS = 4;
    private final EditorContext context;
    private final Library library;
    private final Scope scope;
    private final String type;
    private final Consumer<String> chosen;
    private NodePalette palette;
    /**
     * @param context контекст редактора: даёт слой для списка типов
     * @param library структуры и виджеты проекта; {@code null} — только встроенные и зарегистрированные
     * @param id      идентификатор поля
     * @param type    текущий тип в записи документа; неизвестный остаётся видимым
     * @param scope   какие типы предлагать
     * @param chosen  получает новую запись типа
     */
    TypePicker(EditorContext context, Library library, String id, String type, Scope scope, Consumer<String> chosen) {
        super(Orientation.VERTICAL);
        this.context = context;
        this.library = library;
        this.type = type;
        this.scope = scope;
        this.chosen = chosen;
        id(id);
        spacing(2.0f);
        layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        TypeIcons.Parts parts = TypeIcons.Parts.of(type);
        boolean map = parts.kind().equals("map");
        HBox first = new HBox();
        first.spacing(2.0f);
        first.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).alignItems(Align.CENTER));
        TypeButton main = typeButton(id + ".Element", map ? parts.key() : parts.element(),
                map ? Scope.KEY : scope, this::element);
        first.addChild(main);
        if (scope == Scope.ANY) {
            TypeButton container = new TypeButton(TypeIcons.icon(type), "", TypeIcons.kindTitle(parts.kind()));
            container.id(id + ".Container");
            container.layout(style -> style.width(30.0f).height(EditorStyles.ROW_HEIGHT).flexShrink(0.0f));
            container.onClick(click -> openKinds(container));
            first.addChild(container);
        }
        first.applyQueuedMutations();
        addChild(first);
        if (map) {
            TypeButton value = typeButton(id + ".Value", parts.element(), Scope.SINGLE,
                    next -> choose(new TypeIcons.Parts("map", parts.key(), next).text()));
            HBox second = new HBox();
            second.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f));
            second.addChild(value);
            second.applyQueuedMutations();
            addChild(second);
        }
        applyQueuedMutations();
    }

    /**
     * @param library структуры и виджеты проекта или {@code null}
     * @param scope   какие типы нужны
     * @return записи типов в порядке показа
     */
    static List<String> names(Library library, Scope scope) {
        return Library.in(library, () -> switch (scope) {
            case TEXTUAL -> ParamType.textualNames();
            case KEY -> ParamType.keyNames();
            case STRUCT -> Structs.names().stream().map(name -> STRUCT + name).toList();
            default -> {
                List<String> names = new ArrayList<>(ParamType.names());
                for (String tag : Components.available()) names.add(WIDGET + tag);
                for (String tag : WidgetMembers.tags()) names.add(WidgetMembers.WIDGET + tag);
                yield names;
            }
        });
    }

    /**
     * @param payload то, что тащат
     * @return запись типа: структура проекта или ссылка на его виджет; {@code null}, если это не тип
     */
    static String dragged(DragPayload payload) {
        if (payload.matchesType(PAYLOAD_TYPE) && payload.data() instanceof String name) return name;
        if (payload.matchesType(PalettePanel.PAYLOAD_TYPE) && payload.data() instanceof TypeInfo<?> widget) {
            return WIDGET + dev.sixik.unigui.xaml.component.WidgetMembers.tagOf(widget.name());
        }
        return null;
    }

    /**
     * @param payload то, что тащат
     * @param library структуры и виджеты проекта
     * @return {@code true}, если это тип, которым можно объявить переменную; обычный виджет палитры им не является
     */
    static boolean declares(DragPayload payload, Library library) {
        String name = dragged(payload);
        return name != null && names(library, Scope.ANY).contains(name);
    }

    /**
     * @return тип в записи документа
     */
    String type() {
        return type;
    }

    /**
     * Выбирает тип целиком.
     *
     * @param next запись типа
     */
    void choose(String next) {
        if (!next.equals(type)) chosen.accept(next);
    }

    // ------------------------------------------------------------------ списки

    /**
     * Меняет тип элемента; у словаря это ключ, а тип, который ключом быть не может, становится типом значения.
     */
    private void element(String next) {
        TypeIcons.Parts parts = TypeIcons.Parts.of(type);
        if (!parts.kind().equals("map")) choose(new TypeIcons.Parts(parts.kind(), "", next).text());
        else if (ParamType.keyNames().contains(next)) choose(new TypeIcons.Parts("map", next, parts.element()).text());
        else choose(new TypeIcons.Parts("map", parts.key(), next).text());
    }

    /**
     * Меняет вид коллекции, сохраняя выбранный тип: простой тип становится ключом словаря, а структура — значением.
     *
     * @param kind {@code list}, {@code set}, {@code map} или пустая строка
     */
    void kind(String kind) {
        TypeIcons.Parts parts = TypeIcons.Parts.of(type);
        if (kind.equals(parts.kind())) return;
        List<String> keys = ParamType.keyNames();
        String single = parts.kind().equals("map") && keys.contains(parts.element()) ? parts.key() : parts.element();
        if (!kind.equals("map")) choose(new TypeIcons.Parts(kind, "", single).text());
        else if (keys.contains(single)) choose(new TypeIcons.Parts(kind, single, "string").text());
        else choose(new TypeIcons.Parts(kind, "string", single).text());
    }

    private void openKinds(TypeButton button) {
        ContextMenu menu = new ContextMenu();
        EditorStyles.styleContextMenu(menu);
        String element = TypeIcons.Parts.of(type).element();
        for (String kind : KINDS) {
            String sample = kind.isEmpty() ? element : kind.equals("map") ? "map:string:" + element : kind + ":" + element;
            EditorStyles.addContextMenuItem(menu, TypeIcons.kindTitle(kind), TypeIcons.icon(sample), 110.0f, () -> {
                menu.close();
                kind(kind);
            }).id(id() + ".Container." + TypeIcons.kindTitle(kind));
        }
        RectView bounds = button.layoutBounds();
        OverlayLayer overlay = context.require(OverlayLayer.class);
        overlay.addOverlay(menu);
        overlay.applyQueuedMutations();
        menu.openAt(bounds.x(), bounds.y() + bounds.height() + 2.0f);
    }

    /**
     * Открывает дерево типов с поиском.
     *
     * @param button поле, под которым оно встаёт
     * @param from   какие типы показать
     * @param picked получает выбранный тип
     */
    private void openTypes(TypeButton button, Scope from, Consumer<String> picked) {
        NodeTypeRegistry types = new NodeTypeRegistry();
        List<String> names = names(library, from);
        for (String name : names) {
            String category = name.startsWith(STRUCT) ? from == Scope.STRUCT ? "" : STRUCTURE
                    : WidgetMembers.isReference(name) ? "Widget" : "";
            types.register(NodeType.of(name, TypeIcons.title(name), category, NodeGraphItem::new));
        }
        palette = new NodePalette(types, Math.min(ROWS, Math.max(MIN_ROWS, names.size()))).blueprintLook().catalogOrder().emptyText("No matching types")
                .icons(found -> TypeIcons.icon(found.id()), null);
        palette.searchField().placeholder("Search");
        palette.model().expand(STRUCTURE); // типы проекта видны сразу
        palette.onPick(found -> picked.accept(found.id()));
        RectView bounds = button.layoutBounds();
        OverlayLayer overlay = context.require(OverlayLayer.class);
        overlay.addOverlay(palette);
        overlay.applyQueuedMutations();
        palette.openAt(bounds.x(), bounds.y() + bounds.height() + 2.0f);
    }

    // ------------------------------------------------------------------ перетаскивание

    /**
     * @return открытый список типов или {@code null}; нужно тестам
     */
    NodePalette palette() {
        return palette;
    }

    private TypeButton typeButton(String id, String shown, Scope from, Consumer<String> picked) {
        TypeButton button = new TypeButton(TypeIcons.icon(shown), TypeIcons.title(shown), TypeIcons.title(shown));
        button.id(id);
        button.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f)
                .height(EditorStyles.ROW_HEIGHT));
        button.onClick(click -> openTypes(button, from, picked));
        // На ключ словаря структуру тоже можно бросить: она станет значением.
        Scope droppable = from == Scope.KEY && scope == Scope.ANY ? Scope.ANY : from;
        button.drop = DropController.attach(button).accepts(ACCEPTED)
                .accepts(payload -> {
                    String name = dragged(payload);
                    return name != null && names(library, droppable).contains(name);
                })
                .onDragEnter(event -> button.invalidate(InvalidationFlags.VISUAL))
                .onDragLeave(event -> button.invalidate(InvalidationFlags.VISUAL))
                .onDrop(event -> picked.accept(dragged(event.payload())));
        return button;
    }

    /**
     * Какие типы можно выбрать.
     */
    enum Scope {
        /**
         * Любой тип и вид коллекции: переменные, параметры, аргументы, поля структур.
         */
        ANY,
        /**
         * Любой тип без коллекций: элементы нод {@code List.Make}.
         */
        SINGLE,
        /**
         * Типы, значение которых пишется текстом: литералы.
         */
        TEXTUAL,
        /**
         * Типы, которые могут быть ключом словаря.
         */
        KEY,
        /**
         * Только структуры.
         */
        STRUCT
    }

    /**
     * Поле со значком типа, названием и стрелкой вниз.
     */
    static final class TypeButton extends Button {
        private static final float ICON = 11.0f;
        private static final float ARROW = 9.0f;
        private static final WidgetRender RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
            if (button instanceof TypeButton field) field.paint(draw);
        });

        private final UiIcon icon;
        private final String hint;
        private DropController drop;

        private TypeButton(UiIcon icon, String text, String hint) {
            super(text);
            this.icon = icon;
            this.hint = hint;
            themeEnabled(false);
            focusRingVisible(false);
            focusable(false);
            renderer(RENDERER);
        }

        /**
         * @return полное название того, что выбрано
         */
        String hint() {
            return hint;
        }

        private void paint(DrawScope draw) {
            RectView b = layoutBounds();
            float x = b.x();
            float y = b.y();
            float w = b.width();
            float h = b.height();
            if (w <= 0.0f || h <= 0.0f) return;
            boolean dropping = drop != null && drop.hovering();
            draw.roundedRectFilled(x, y, w, h, EditorStyles.RADIUS, dropping ? EditorStyles.ACCENT_SOFT
                    : hovered() ? EditorStyles.BG_BUTTON_HOVER : EditorStyles.BG_BUTTON);
            draw.roundedRectStroke(x, y, w, h, EditorStyles.RADIUS,
                    dropping ? EditorStyles.TAB_ACCENT : EditorStyles.BORDER_SUBTLE, 1.0f);
            ColorView color = hovered() ? EditorStyles.TEXT_BOLD : EditorStyles.TEXT_PRIMARY;
            icon.draw(draw, x + 5.0f, y + (h - ICON) * 0.5f, ICON, color);
            EditorIcons.CHEVRON_DOWN.draw(draw, x + w - ARROW - 3.0f, y + (h - ARROW) * 0.5f, ARROW, EditorStyles.TEXT_LABEL);
            if (text().isEmpty()) return;
            RichText name = RichText.plain(text());
            float left = x + 5.0f + ICON + 5.0f;
            float height = TextEngine.measureTextHeight(draw.context(), name);
            draw.pushTextClip(left, y, Math.max(0.0f, x + w - ARROW - 5.0f - left), h);
            try {
                TextEngine.drawInline(draw, name, left, y + Math.max(0.0f, h - height) * 0.5f,
                        TextEngine.measureLineWidth(draw.context(), name), height, Paint.fill(color));
            } finally {
                draw.popClip();
            }
        }
    }
}
