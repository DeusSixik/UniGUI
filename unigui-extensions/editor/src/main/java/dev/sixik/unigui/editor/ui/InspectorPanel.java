package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.render.UiIcon;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.ContextMenus;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.style.*;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.dnd.DropController;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.TextRuns;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.component.Promotions;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.*;
import dev.sixik.unigui.xaml.pack.PackFonts;
import dev.sixik.unigui.xaml.project.Project;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.ShaderParameterProperties;
import dev.sixik.unigui.xaml.schema.ValueKind;
import dev.sixik.unigui.xaml.shader.ShaderParameter;

import java.util.*;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.IntConsumer;

/**
 * Свойства выбранного узла. Пустое поле означает «не задано» (действует значение по умолчанию), любое другое
 * значение записывается в документ правкой с историей отмены. Некорректное значение подсвечивается под полем.
 */
final class InspectorPanel extends SessionPanel {
    private final List<BooleanSupplier> layoutChecks = new ArrayList<>();
    private static final List<Pair> PAIRS = List.of(
            new Pair("x", "y", "Position", "X", "Y"),
            new Pair("width", "height", "Size", "W", "H"),
            new Pair("minWidth", "minHeight", "Min Size", "W", "H"),
            new Pair("maxWidth", "maxHeight", "Max Size", "W", "H"));
    private static final float LABEL_WIDTH = 100.0f;
    /**
     * Группа действий виджета, как Events в Details у Unreal.
     */
    private static final String EVENTS = "Events";
    /**
     * Группа содержимого: текст, подсказка, значок.
     */
    private static final String MAIN = "Content";
    private static final String TYPOGRAPHY = "Typography";
    private static final List<String> TEXT_PROPERTIES = List.of("font", "fontSize", "color", "textColor",
            "textBrush", "lineHeight", "wrap", "overflowMode", "marqueeSpeed", "marqueeGap");
    /**
     * Фон: набор строк зависит от того, цвет это, картинка или шейдер.
     */
    private static final String BACKGROUND = "Background";
    private static final String INTERACTION = "Interaction background";
    private static final String BORDER = "Border";
    /**
     * Подпись пустого поля, когда у выбранных виджетов значения разные.
     */
    private static final String MIXED = "Multiple values";
    /**
     * То же для узких числовых полей.
     */
    private static final String MIXED_SHORT = "—";
    private static final String NOT_SET = "(default)";
    private final ComponentView componentView;
    private final VBox content = new VBox();
    private final Map<String, TextField> fields = new LinkedHashMap<>();
    private final Map<String, ComboBox> combos = new LinkedHashMap<>();
    private final Map<String, Label> problems = new LinkedHashMap<>();
    /**
     * Группа Grid нужна редко и длинная, поэтому изначально свёрнута.
     */
    private final Set<String> collapsed = new HashSet<>(List.of("Grid layout"));
    private final TextField search = EditorStyles.searchField();
    private final PartPreview partPreview = new PartPreview();
    /**
     * Строки свойств с текстом, по которому их ищет поле поиска.
     */
    private final Map<Widget, String> searchable = new LinkedHashMap<>();
    /**
     * Заголовок и тело каждой группы свойств: при поиске группа без находок скрывается целиком.
     */
    private final Map<String, List<Widget>> sections = new LinkedHashMap<>();
    /**
     * Действия, которым автор решил дать команду игры: вместо кнопки показывается поле с именем команды.
     */
    private final Set<String> commands = new HashSet<>();
    /**
     * Параметры шейдера фона, показанные строками, по именам свойств {@code Shader.<имя>}.
     */
    private final Map<String, ShaderParameter> shaderParameters = new LinkedHashMap<>();
    private final Label nameProblem = new Label("");
    /**
     * Кнопки ключей по свойствам; есть, только пока выбрана анимация.
     */
    private final Map<String, ToolButton> keys = new LinkedHashMap<>();
    private UiNode shown;
    /**
     * Все узлы, которые правит панель; {@link #shown} среди них последний.
     */
    private List<UiNode> group = List.of();
    /**
     * Метка набора в одном поле для нескольких виджетов: он отменяется одним шагом.
     */
    private Object typing = new Object();
    private String typed = "";
    /**
     * Вид фона, который выбран, но в документе ещё не виден: картинка пока не поставлена.
     */
    private BackgroundRows.Type pendingBackground;
    private StateBackgroundRows interaction = StateBackgroundRows.HOVER;
    private BackgroundRows.Type pendingInteraction;
    private List<BackgroundRows.Type> interactionTypes = List.of();
    private ContractDetails details;
    private boolean syncing;
    private boolean applying;
    private FlatField nameField;
    private Checkbox variableBox;
    InspectorPanel(ComponentView componentView) {
        this.componentView = componentView;
    }

    private static Set<String> names(Inspector.Inspection inspection) {
        Set<String> names = new LinkedHashSet<>();
        for (Inspector.PropertyView property : inspection.properties()) names.add(property.name());
        return names;
    }

    private static Inspector.PropertyView titled(Inspector.PropertyView property, String title) {
        return new Inspector.PropertyView(property.name(), title, property.category(), property.kind(),
                property.defaultValue(), property.description(), property.valueText(), property.bindable(),
                property.problem(), property.options(), property.styleValue());
    }

    private static void show(Widget widget, boolean visible) {
        if (widget instanceof WidgetBase base) {
            base.visibility(visible ? Visibility.VISIBLE : Visibility.COLLAPSED);
        }
    }

    private static void show(Label label, String text) {
        label.text(text == null ? "" : text);
        label.visibility(text == null || text.isEmpty() ? Visibility.COLLAPSED : Visibility.VISIBLE);
    }

    private static HBox propertyRow() {
        HBox row = new HBox();
        row.spacing(4.0f);
        row.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).minHeight(EditorStyles.ROW_HEIGHT));
        return row;
    }

    private static Label rowLabel(String text, boolean set) {
        Label name = new Label(text);
        name.color(set ? EditorStyles.TEXT_PRIMARY : EditorStyles.TEXT_LABEL);
        name.layout(style -> style.width(LABEL_WIDTH).height(EditorStyles.ROW_HEIGHT).flexShrink(0.0f));
        return name;
    }

    /**
     * Отступы узла в порядке «верх, право, низ, лево»; незаданные и нечисловые — нули.
     */
    private static double[] insets(EditorSession session, UiNode node, String property) {
        String text = node.attributeText(property).orElse(null);
        if (text == null) text = Inspector.styleValue(session, node, property);
        return insets(text);
    }

    private static double[] insets(String text) {
        try {
            ValueEditing.InsetsValue value = ValueEditing.InsetsValue.parse(text == null ? "0" : text);
            return new double[]{value.top(), value.right(), value.bottom(), value.left()};
        } catch (IllegalArgumentException custom) {
            return new double[4];
        }
    }

    @Override
    public String id() {
        return UiEditor.INSPECTOR;
    }

    @Override
    public String title() {
        return "Inspector";
    }

    @Override
    public UiIcon icon() {
        return EditorIcons.INSPECTOR;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.RIGHT;
    }

    @Override
    public float share() {
        return 0.28f;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        content.spacing(1.0f);
        content.layout(style -> style.widthPercent(100.0f).padding(6.0f, 2.0f, 4.0f, 10.0f));
        ScrollView scroll = new ScrollView(content) {
            @Override
            public void tick(dev.sixik.unigui.api.core.FrameContext frame) {
                super.tick(frame);
                partPreview.updateState();
                for (int index = 0; index < layoutChecks.size(); index++) {
                    if (layoutChecks.get(index).getAsBoolean()) {
                        // A partially typed column count can switch between auto-fit and fixed.
                        var columns = fields.get("gridColumns");
                        if (columns != null && uiContext() != null && uiContext().focusManager().isFocused(columns)) return;
                        rebuild();
                        break;
                    }
                }
            }
        };
        scroll.id("inspector.scroll");
        EditorStyles.styleScroll(scroll);
        scroll.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f));
        search.id("inspector.search");
        search.placeholder("Search properties");
        search.onTextChanged(event -> applySearch());
        VBox root = new VBox();
        root.layout(style -> style.sizePercent(100.0f, 100.0f));
        root.addChild(EditorStyles.searchBar(search));
        root.addChild(scroll);
        root.applyQueuedMutations();
        editorContext.events().on(PalettePanel.TypesChanged.class, change -> {
            if (combos.containsKey("font") && !applying) rebuild();
        });
        editorContext.events().on(StylePackPanel.Selected.class, change -> {
            if (shown != null && !applying) rebuild();
        });
        componentView.onEntry(this::rebuild);
        componentView.subscribe(partPreview::refresh);
        componentView.animation().subscribe(this::animation);
        return root;
    }

    @Override
    protected void leaving(DocumentView previous) {
        partPreview.clear();
    }

    @Override
    protected void bound(EditorSession next) {
        rebuild();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        switch (change.kind()) {
            case SELECTION_CHANGED -> {
                pendingInteraction = null;
                // Инспектор показывает либо узел, либо запись контракта.
                if (current.selected().isPresent() && componentView.entry().isPresent()) componentView.entry(null);
                else rebuild();
            }
            case REVERTED -> {
                pendingInteraction = null;
                rebuild();
            }
            case DOCUMENT_CHANGED -> {
                // Свои же правки поля не пересобирают: иначе поле теряло бы фокус на каждой букве.
                if (details != null && details.applying()) return;
                if (applying) {
                    refreshProblems();
                    refreshKeys();
                } else {
                    pendingInteraction = null;
                    rebuild();
                }
            }
            default -> {
            }
        }
    }

    // ------------------------------------------------------------------ несколько виджетов

    /**
     * Поля показывают кадр анимации только при записи; пока время идёт, их не трогаем.
     */
    private void animation(AnimationView.Change change) {
        AnimationView animation = componentView.animation();
        if (animation.moving()) return;
        if (change != AnimationView.Change.TIME || animation.recording()) rebuild();
        else refreshKeys();
    }

    private Optional<AnimationRecorder> recorder() {
        return componentView.animation().active()
                ? session().map(session -> new AnimationRecorder(session, componentView.animation())) : Optional.empty();
    }

    /**
     * При записи поле показывает значение в этот момент анимации, а не обычное значение виджета.
     */
    private Inspector.Inspection inspect(EditorSession session, UiNode node) {
        Inspector.Inspection plain = Inspector.inspect(session, node, layoutChecks::add);
        AnimationRecorder recorder = componentView.animation().recording() ? recorder().orElse(null) : null;
        if (recorder == null) return plain;
        List<Inspector.PropertyView> properties = plain.properties().stream().map(view ->
                recorder.track(node, view.name()).isEmpty() ? view : new Inspector.PropertyView(view.name(), view.displayName(),
                        view.category(), view.kind(), view.defaultValue(), view.description(),
                        recorder.value(node, view.name()).orElse(view.valueText()), view.bindable(), view.problem(),
                        view.options(), view.styleValue())).toList();
        return new Inspector.Inspection(plain.node(), plain.known(), plain.typeName(), plain.displayName(), plain.category(),
                plain.description(), properties, plain.slots(), plain.unknown());
    }

    /**
     * Кнопка ключа в конце строки: стоит ли здесь ключ, есть ли у свойства дорожка, и поставить или убрать его.
     */
    private Optional<Widget> keyButton(String property) {
        UiNode node = shown;
        AnimationRecorder recorder = several() ? null : recorder().orElse(null);
        if (recorder == null || recorder.animation().isEmpty() || recorder.property(node, property).isEmpty())
            return Optional.empty();
        ToolButton key = new ToolButton(EditorIcons.KEY, "Key");
        key.id("inspector.key." + property);
        key.layout(style -> style.size(16.0f, EditorStyles.ROW_HEIGHT).flexShrink(0.0f));
        key.onClick(click -> {
            if (recorder.toggle(node, property)) return;
            Label message = problems.get(property);
            if (message != null) show(message, "Set a value first, then add a key.");
        });
        keys.put(property, key);
        return Optional.of(key);
    }

    private void refreshKeys() {
        AnimationRecorder recorder = recorder().orElse(null);
        if (recorder == null || shown == null || keys.isEmpty()) return;
        float time = componentView.animation().time();
        String target = WidgetVariables.name(shown).orElse("");
        var animation = recorder.animation().orElse(null);
        keys.forEach((property, button) -> {
            var track = animation == null ? null : animation.track(target, property).orElse(null);
            boolean here = track != null && track.key(time).isPresent();
            button.icon(here ? EditorIcons.KEY_SET : EditorIcons.KEY);
            button.iconColor(track != null ? EditorStyles.WARNING_YELLOW : EditorStyles.TEXT_MUTED);
            button.active(here);
        });
    }

    private void rebuild() {
        layoutChecks.clear();
        keys.clear();
        content.clearChildren();
        fields.clear();
        combos.clear();
        problems.clear();
        searchable.clear();
        sections.clear();
        shaderParameters.clear();
        details = null;
        EditorSession session = session().orElse(null);
        UiNode selected = session == null ? null : session.selected().orElse(null);
        partPreview.bind(session, selected, selected != null && session.selection().size() == 1);
        if (selected != shown) {
            commands.clear();
            pendingBackground = null;
            pendingInteraction = null;
            interaction = StateBackgroundRows.HOVER;
        }
        shown = selected;
        group = selected == null ? List.of() : session.selection();
        typing = new Object();
        ComponentView.Entry entry = componentView.entry().orElse(null);
        if (session != null && shown == null && entry != null && ContractDetails.exists(session, componentView.graph(), entry)) {
            details = new ContractDetails(context(), session, componentView, entry, this::rebuild);
            details.fill(content);
            content.applyQueuedMutations();
            EditorStyles.apply(content);
            return;
        }
        if (shown == null) {
            Label empty = EditorStyles.caption(session == null ? "No document" : "Select a widget");
            empty.layout(style -> style.margin(2.0f, 6.0f));
            content.addChild(empty);
            content.applyQueuedMutations();
            EditorStyles.apply(content);
            return;
        }

        Inspector.Inspection inspection = several() ? common(session) : inspect(session, shown);
        content.addChild(several() ? severalHeading() : heading(inspection));
        if (!several() && !UiEdits.isComponentRoot(session.document().root(), shown)) nameRow(session);

        syncing = true;
        try {
            // Текст и события правят чаще всего, а раскладка — это десятки строк: её группы идут следом.
            Map<String, List<Inspector.PropertyView>> groups = groups(inspection);
            List<Inspector.PropertyView> actions = several() ? List.of() : actions(inspection);
            List<Inspector.PropertyView> main = groups.remove(MAIN);
            if (main != null) addGroup(session, MAIN, main);
            var typography = groups.remove(TYPOGRAPHY);
            if (typography != null) {
                typography.sort(Comparator.comparingInt(property -> TEXT_PROPERTIES.indexOf(property.name())));
                addGroup(session, TYPOGRAPHY, typography);
            }
            if (!actions.isEmpty()) addGroup(session, EVENTS, actions);
            if (partPreview.available()) content.addChild(partPreview.controls());
            // Не разделяем обычный фон и его состояния другими частями кнопки.
            Set<String> order = new LinkedHashSet<>();
            if (groups.containsKey(INTERACTION)) {
                order.add(BACKGROUND);
                order.add(INTERACTION);
            }
            for (StylePart part : partPreview.parts()) order.add(part.name());
            order.addAll(List.of(BACKGROUND, BORDER, "Effects"));
            order.addAll(groups.keySet());
            for (String name : order) {
                var fields = groups.get(name);
                if (fields != null) addCategory(session, name, fields);
            }
            partPreview.refresh();
        } finally {
            syncing = false;
        }
        if (!several() && Anchors.supported(session, shown)) {
            SectionHeader header = new SectionHeader("▾ Anchor");
            header.id("inspector.group.Anchor");
            content.addChild(header);
            content.addChild(Anchors.picker(session, shown, this::rebuild));
        }
        for (UiProperty unknown : inspection.unknown()) {
            content.addChild(EditorStyles.caption(unknown.displayName() + " (not in schema)"));
        }
        content.applyQueuedMutations();
        EditorStyles.apply(content);
        refreshKeys();
        applySearch();
    }

    private boolean several() {
        return group.size() > 1;
    }

    private Widget severalHeading() {
        VBox head = new VBox();
        head.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(0.0f, 2.0f, 0.0f, 4.0f));
        Label count = new Label(group.size() + " widgets");
        count.id("inspector.several");
        count.color(EditorStyles.TEXT_BOLD);
        Set<String> types = new LinkedHashSet<>();
        for (UiNode node : group) types.add(node.type().local());
        Label names = EditorStyles.caption(String.join(", ", types));
        names.layout(style -> style.widthPercent(100.0f));
        head.addChild(count);
        head.addChild(names);
        head.applyQueuedMutations();
        return head;
    }

    /**
     * Свойства, которые есть у всех выбранных виджетов. Разные значения показываются пустым полем; привязанные к
     * контракту пропускаются, чтобы общее значение не стёрло привязку.
     */
    private Inspector.Inspection common(EditorSession session) {
        Inspector.Inspection main = inspect(session, shown);
        List<Inspector.Inspection> others = group.stream().filter(node -> node != shown).map(node -> inspect(session, node)).toList();
        List<Inspector.PropertyView> properties = new ArrayList<>();
        for (Inspector.PropertyView property : main.properties()) {
            String name = property.name();
            if (name.equals("text") && group.stream().anyMatch(node -> TextRuns.property(node) != null)) continue;
            if (name.equals("id") || group.stream().anyMatch(node -> Promotions.binding(node, name).isPresent() || dataBound(node, name)))
                continue;
            boolean everywhere = true;
            boolean same = true;
            for (Inspector.Inspection other : others) {
                Inspector.PropertyView view = other.properties().stream().filter(found -> found.name().equals(name)
                        && found.kind() == property.kind() && found.options().equals(property.options())).findFirst().orElse(null);
                if (view == null) {
                    everywhere = false;
                    break;
                }
                same &= Objects.equals(view.valueText(), property.valueText())
                        && (property.set() || Objects.equals(view.styleValue(), property.styleValue()));
            }
            if (!everywhere) continue;
            properties.add(same ? property : new Inspector.PropertyView(name, property.displayName(), property.category(),
                    property.kind(), MIXED, property.description(), null, property.bindable(), property.problem(),
                    property.options()));
        }
        return new Inspector.Inspection(main.node(), main.known(), main.typeName(), main.displayName(), main.category(),
                main.description(), properties, main.slots(), List.of());
    }

    /**
     * Одна правка для всех выбранных виджетов.
     */
    private Edit forAll(Function<UiNode, Edit> edit) {
        if (!several()) return edit.apply(shown);
        List<Edit> edits = group.stream().map(edit).toList();
        return Edits.group(edits.get(0).label(), edits);
    }

    /**
     * Заголовок панели: значок типа, имя и описание.
     */
    private Widget heading(Inspector.Inspection inspection) {
        HBox head = new HBox();
        head.spacing(6.0f);
        head.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).margin(0.0f, 0.0f, 0.0f, 4.0f)
                .alignItems(Align.CENTER));
        CanvasWidget tile = new CanvasWidget();
        tile.layout(style -> style.size(24.0f, 24.0f).flexShrink(0.0f));
        var icon = EditorIcons.forWidget(inspection.typeName());
        tile.onDraw(draw -> {
            var b = tile.layoutBounds();
            draw.addRectFilled(b.x(), b.y(), b.width(), b.height(), 4.0f, EditorStyles.ACCENT_SOFT);
            icon.draw(EditorStyles.scope(draw, tile), b.x() + 5.0f, b.y() + 5.0f, 14.0f, EditorStyles.INFO_BLUE);
        });
        Label name = new Label(inspection.typeName() + (inspection.known() ? "" : " (unknown type)"));
        name.color(EditorStyles.TEXT_BOLD);
        VBox text = new VBox();
        text.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).minWidth(0.0f));
        text.addChild(name);
        if (!inspection.description().isBlank()) {
            Label description = EditorStyles.caption(inspection.description());
            description.layout(style -> style.widthPercent(100.0f));
            text.addChild(description);
        }
        text.applyQueuedMutations();
        head.addChild(tile);
        head.addChild(text);
        head.applyQueuedMutations();
        return head;
    }

    /**
     * Категории схемы; длинная Layout делится, чтобы редкие свойства сетки не мешали частым.
     */
    private Map<String, List<Inspector.PropertyView>> groups(Inspector.Inspection inspection) {
        Map<String, List<Inspector.PropertyView>> groups = new LinkedHashMap<>();
        Set<String> names = names(inspection);
        boolean background = BackgroundRows.supported(names);
        boolean border = BorderRows.supported(names);
        boolean text = names.contains("font");
        boolean aliases = text && names.contains("color") && names.contains("textColor");
        String gridLayout = partPreview.parts().contains(StylePart.GRAPH_GRID) ? "Grid layout" : "Grid";
        for (Map.Entry<String, List<Inspector.PropertyView>> category : inspection.byCategory().entrySet()) {
            for (Inspector.PropertyView property : category.getValue()) {
                // Имя виджета стоит в заголовке, а действия собраны в своей группе.
                if (property.name().equals("id") || action(property)) continue;
                if (text && TEXT_PROPERTIES.contains(property.name())) {
                    if (property.name().startsWith("marquee") && !several()
                            && !shown.attributeText("overflowMode", "").replace('-', '_').equalsIgnoreCase("marquee_on_hover"))
                        continue;
                    // У кнопок color — старое имя textColor. Сохраняем используемое в документе написание.
                    if (aliases && property.name().equals(shown.property("color").isPresent()
                            && shown.property("textColor").isEmpty() ? "textColor" : "color")) continue;
                    String title = switch (property.name()) {
                        case "fontSize" -> "Size";
                        case "textColor" -> "Color";
                        case "textBrush" -> "Brush";
                        case "overflowMode" -> "Overflow";
                        default -> property.displayName();
                    };
                    groups.computeIfAbsent(TYPOGRAPHY, ignored -> new ArrayList<>()).add(titled(property, title));
                    continue;
                }
                String part = partPreview.group(property.name());
                if (property.name().equals("focusRingVisible")) part = partPreview.group("focusRingColor");
                String group = part != null ? part
                        : category.getKey().equals("Layout") && property.name().toLowerCase().startsWith("grid")
                        ? gridLayout : background && BackgroundRows.owns(property.name()) ? BACKGROUND
                        : StateBackgroundRows.owner(property.name()) != null ? INTERACTION
                        : border && BorderRows.owns(property.name()) ? BORDER : category.getKey();
                groups.computeIfAbsent(group, ignored -> new ArrayList<>()).add(property);
            }
        }
        return groups;
    }

    private void addCategory(EditorSession session, String name, List<Inspector.PropertyView> properties) {
        if (name.equals(BACKGROUND)) addBackground(session, properties);
        else if (name.equals(INTERACTION)) addStateBackground(session, properties);
        else if (name.equals(BORDER)) addBorder(session, properties);
        else addGroup(session, name, properties);
    }

    /** Показывает оформление одного интерактивного состояния и только выбранный для него тип фона. */
    private void addStateBackground(EditorSession session, List<Inspector.PropertyView> properties) {
        Set<String> names = new LinkedHashSet<>();
        for (Inspector.PropertyView property : properties) names.add(property.name());
        var states = Arrays.stream(StateBackgroundRows.values()).filter(state -> !state.types(names).isEmpty()).toList();
        if (states.isEmpty()) return;
        if (!states.contains(interaction)) interaction = states.get(0);
        var state = interaction;
        var types = state.types(names);
        // Привязки снимают явно в меню поля. Смена вида не должна обрывать контракт компонента.
        var linked = types.stream().filter(type -> group.stream().anyMatch(node ->
                dataBound(node, state.property(type)) || Promotions.binding(node, state.property(type)).isPresent())).toList();
        interactionTypes = linked.isEmpty() ? types : List.of();
        var controls = new VBox();
        controls.layout(style -> style.widthPercent(100).flexShrink(0));
        controls.spacing(3);
        if (states.size() > 1) {
            controls.addChild(selector("stateBackground.state", "State", states.stream().map(s -> s.title).toList(),
                    states.indexOf(state), index -> {
                        interaction = states.get(index);
                        pendingInteraction = null;
                        rebuild();
                    }));
        }
        var editable = linked.isEmpty() ? types : linked;
        var current = state.of(shown, editable);
        boolean mixed = several() && group.stream().anyMatch(node -> state.of(node, editable) != current);
        var selected = mixed ? null : current;
        if (pendingInteraction != null && editable.contains(pendingInteraction)) selected = pendingInteraction;
        var choices = new ArrayList<BackgroundRows.Type>();
        if (mixed) choices.add(null);
        if (linked.isEmpty()) choices.add(BackgroundRows.Type.DEFAULT);
        choices.addAll(editable);
        var titles = choices.stream().map(type -> type == null ? MIXED : type.title()).toList();
        controls.addChild(selector("stateBackground.type", states.size() > 1 ? "Type" : state.title, titles,
                choices.indexOf(selected), i -> {
                    var choice = choices.get(i);
                    pendingInteraction = choice == BackgroundRows.Type.DEFAULT ? null : choice;
                    // Ввод цвета сохраняет фокус, поэтому значение могло измениться после построения списка.
                    if (choice == BackgroundRows.Type.DEFAULT
                            && group.stream().anyMatch(node -> state.of(node, types) != BackgroundRows.Type.DEFAULT)) {
                        session.apply(forAll(node -> state.replace(node, null, null, types)));
                    } else rebuild();
                }));
        if (!linked.isEmpty()) controls.addChild(EditorStyles.caption("Unlink the value to change its type.").wrap(true));
        controls.applyQueuedMutations();

        List<Inspector.PropertyView> visible = new ArrayList<>();
        for (var property : properties) {
            if (property.name().equals(state.property(selected))) visible.add(titled(property, selected.title()));
        }
        addGroup(session, INTERACTION, visible, controls);
        String keywords = (INTERACTION + " state type " + String.join(" ", names) + " " + String.join(" ", titles)
                + " " + String.join(" ", properties.stream().map(Inspector.PropertyView::displayName).toList()))
                .toLowerCase(Locale.ROOT);
        Widget body = sections.get(INTERACTION).get(1);
        for (Widget row : body.children()) searchable.put(row, keywords);
    }

    /**
     * Группа фона: список видов и строки выбранного вида. Картинку или шейдер можно бросить на любую её часть: вид
     * выберется сам.
     */
    private void addBackground(EditorSession session, List<Inspector.PropertyView> properties) {
        Set<String> names = new LinkedHashSet<>();
        for (Inspector.PropertyView property : properties) names.add(property.name());
        UiNode node = shown;
        BackgroundRows.Type type = pendingBackground != null ? pendingBackground : BackgroundRows.of(node);
        List<Inspector.PropertyView> visible = new ArrayList<>();
        for (Inspector.PropertyView property : properties) {
            if (!BackgroundRows.shows(property.name(), type, node)
                    && !(resourceReference(node, property.name()) && (property.name().equals("backgroundVisible")
                    || property.name().equals("backgroundKind")))) continue;
            String title = type == BackgroundRows.Type.TEXTURE && property.name().equals("background")
                    ? "Underlay color" : BackgroundRows.title(property.name(), property.displayName());
            visible.add(titled(property, title));
        }
        visible.sort(Comparator.comparingInt(property -> BackgroundRows.rank(property.name())));
        if (type == BackgroundRows.Type.SHADER && !several()) {
            // Параметры шейдера идут под самим шейдером: у каждого виджета свои значения.
            String shader = node.attributeText(BackgroundRows.property(type), "").trim();
            if (!shader.isEmpty()) {
                List<ShaderParameter> declared = Assets.of(context()).shaderParameters(shader);
                for (var parameter : declared) {
                    shaderParameters.put(ShaderParameterProperties.PREFIX + parameter.name(),
                            parameter);
                }
                visible.addAll(ShaderParameterRows.views(node, shader, declared));
            }
        }

        List<BackgroundRows.Type> types = BackgroundRows.types(names);
        Widget row = typeRow("background", types.stream().map(BackgroundRows.Type::title).toList(), types.indexOf(type),
                index -> background(types.get(index)));
        addGroup(session, BACKGROUND, visible, row);
        sections.get(BACKGROUND).forEach(this::acceptBackground);
    }

    /**
     * Строка Type в начале группы: от вида зависит, какие поля стоят под ней. Первый вид — «не задано».
     */
    private Widget typeRow(String group, List<String> titles, int selected, IntConsumer chosen) {
        Widget row = selector(group + ".type", "Type", titles, selected, chosen);
        searchable.put(row, group + " type");
        return row;
    }

    private Widget selector(String id, String label, List<String> titles, int selected, IntConsumer chosen) {
        ComboBox choice = new ComboBox();
        choice.id("inspector." + id);
        choice.items(titles);
        choice.silentSelectedIndex(Math.max(0, selected));
        choice.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        choice.onSelectionChanged(event -> {
            if (!syncing && choice.selectedIndex() >= 0) chosen.accept(choice.selectedIndex());
        });
        HBox row = propertyRow();
        row.addChild(rowLabel(label, selected > 0));
        row.addChild(choice);
        row.applyQueuedMutations();
        return row;
    }

    /**
     * Группа рамки: список видов, один цвет вместо двух, толщина и скругление.
     */
    private void addBorder(EditorSession session, List<Inspector.PropertyView> properties) {
        UiNode node = shown;
        BorderRows.Type type = BorderRows.of(node);
        List<Inspector.PropertyView> visible = new ArrayList<>();
        for (Inspector.PropertyView property : properties) {
            if (BorderRows.shows(property.name(), type, node) || resourceReference(node, property.name())) {
                visible.add(titled(property, BorderRows.title(property.name(), property.displayName(), node)));
            }
        }
        visible.sort(Comparator.comparingInt(property -> BorderRows.rank(property.name())));
        List<BorderRows.Type> types = List.of(BorderRows.Type.values());
        addGroup(session, BORDER, visible, typeRow("border", types.stream().map(BorderRows.Type::title).toList(),
                types.indexOf(type), index -> border(types.get(index))));
    }

    /**
     * Меняет вид рамки выбранного виджета.
     *
     * @param type новый вид
     */
    void border(BorderRows.Type type) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return;
        session.apply(forAll(node -> BorderRows.choose(node, type)));
        rebuild();
    }

    /**
     * Картинка или шейдер, брошенные мимо своего поля, но на группу фона.
     */
    private void acceptBackground(Widget part) {
        DropController.attach(part).accepts(Assets.PAYLOAD_TYPE)
                .accepts(payload -> Assets.dropped(payload, GameAssets.Kind.TEXTURE).isPresent()
                        || Assets.dropped(payload, GameAssets.Kind.SHADER).isPresent())
                .onDrop(event -> dropBackground((Assets.Ref) event.payload().data()));
    }

    /**
     * Ставит ассет фоном выбранного виджета.
     *
     * @param ref картинка или шейдер
     * @return {@code true}, если документ изменился
     */
    boolean dropBackground(Assets.Ref ref) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return false;
        BackgroundRows.Type type = ref.kind() == GameAssets.Kind.SHADER ? BackgroundRows.Type.SHADER : BackgroundRows.Type.TEXTURE;
        Set<String> names = names(Inspector.inspect(session.schema(), shown));
        if (!BackgroundRows.supported(names) || !BackgroundRows.types(names).contains(type)) return false;
        pendingBackground = null;
        return session.apply(forAll(node -> BackgroundRows.place(node, names, type,
                assetEdit(session, node, BackgroundRows.property(type), ref.id()))));
    }

    /**
     * Меняет вид фона выбранного виджета; поля прежнего вида остаются в документе.
     *
     * @param type новый вид
     */
    void background(BackgroundRows.Type type) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return;
        Set<String> names = names(Inspector.inspect(session.schema(), shown));
        pendingBackground = type;
        if (several() || BackgroundRows.of(shown) != type)
            session.apply(forAll(node -> BackgroundRows.choose(node, names, type)));
        if (BackgroundRows.of(shown) == type) pendingBackground = null;
        rebuild();
    }

    /**
     * Правка, которая ставит ассет в свойство. Вместе с картинкой записывается её настоящий размер, если у свойства есть
     * поля размера: без него пропорции и девять частей считались бы от 16×16.
     */
    private Edit assetEdit(EditorSession session, UiNode node, String property, String id) {
        List<Edit> edits = new ArrayList<>();
        edits.add(Edits.setProperty(node, property, id));
        var type = session.schema().type(node.type()).orElse(null);
        String width = property + "Width";
        String height = property + "Height";
        if (type != null && type.property(width).isPresent() && type.property(height).isPresent()) {
            for (String stale : List.of(width, height)) {
                if (node.property(stale).isPresent()) edits.add(Edits.removeProperty(node, stale));
            }
            Assets.of(context()).size(id).ifPresent(size -> {
                // 16×16 — размер по умолчанию: у обычных текстур игры документ остаётся коротким.
                if (size.width() != 16) edits.add(Edits.setProperty(node, width, Integer.toString(size.width())));
                if (size.height() != 16) edits.add(Edits.setProperty(node, height, Integer.toString(size.height())));
            });
        }
        Edit set = edits.size() == 1 ? edits.get(0) : Edits.group("Set " + property, edits);
        return exclusiveBackground(node, property, set);
    }

    private Edit exclusiveBackground(UiNode node, String name, Edit set) {
        return StateBackgroundRows.owner(name) == interaction
                ? interaction.replace(node, name, set, interactionTypes) : set;
    }

    /**
     * Свойство — действие виджета, а не значение: {@code onClick}, событие вложенного компонента.
     */
    private boolean action(Inspector.PropertyView property) {
        if (property.kind() != ValueKind.BINDING_OR_ACTION) return false;
        return session().flatMap(session -> session.schema().type(shown.type()))
                .map(type -> type.property(property.name()).orElse(null))
                .filter(PropertyInfo::action).isPresent();
    }

    private List<Inspector.PropertyView> actions(Inspector.Inspection inspection) {
        return inspection.properties().stream().filter(this::action).toList();
    }

    /**
     * Имя виджета и флажок Is Variable: с ним виджет виден графу под этим именем.
     */
    private void nameRow(EditorSession session) {
        UiNode node = shown;
        String name = WidgetVariables.name(node).orElse("");
        HBox row = propertyRow();
        row.spacing(6.0f);
        FlatField field = new FlatField(name, next -> rename(next)).boxed();
        field.id("inspector.name");
        field.placeholder("Name");
        Checkbox box = new Checkbox();
        box.id("inspector.variable");
        box.text("Is Variable");
        box.silentChecked(!name.isEmpty());
        box.onCheckedChanged(event -> variable(box.checked()));
        box.layout(style -> style.flexShrink(0.0f));
        nameField = field;
        variableBox = box;
        row.addChild(field);
        row.addChild(box);
        row.applyQueuedMutations();
        content.addChild(row);
        nameProblem.color(EditorStyles.ERROR_RED);
        nameProblem.layout(style -> style.widthPercent(100.0f).margin(2.0f, 0.0f, 0.0f, 2.0f));
        show(nameProblem, "");
        content.addChild(nameProblem);
    }

    /**
     * Переименовывает выбранный виджет вместе с нодами графа, которые к нему обращаются.
     *
     * @param name новое имя
     * @return {@code true}, если переименован
     */
    boolean rename(String name) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return false;
        boolean done = Renames.widget(session, shown, name);
        if (!done) {
            var found = session.diagnostics(EditorSession.Channel.EDIT);
            rebuild();
            show(nameProblem, found.isEmpty() ? "The name was rejected." : found.get(0).message());
        }
        return done;
    }

    /**
     * Включает или выключает Is Variable у выбранного виджета.
     *
     * @param value {@code true} — дать виджету имя, {@code false} — убрать; имя, нужное графу, остаётся
     * @return {@code true}, если флажок изменён
     */
    boolean variable(boolean value) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return false;
        UiNode root = session.document().root();
        if (value) return rename(WidgetVariables.freshName(root, shown));
        String name = WidgetVariables.name(shown).orElse("");
        int usages = WidgetVariables.usages(root, List.of(name)).size();
        if (usages > 0) {
            rebuild();
            show(nameProblem, "The graph uses this widget in " + usages + (usages == 1 ? " node." : " nodes."));
            return false;
        }
        List<String> animations = AnimationEdits.using(root, List.of(name));
        if (!animations.isEmpty()) {
            rebuild();
            show(nameProblem, "Animation '" + animations.get(0) + "' moves this widget.");
            return false;
        }
        return session.apply(Edits.removeProperty(shown, "id"));
    }

    /**
     * Показывает только строки, подходящие под поиск.
     */
    private void applySearch() {
        String query = search.text().trim().toLowerCase();
        for (Map.Entry<Widget, String> row : searchable.entrySet()) {
            if (row.getKey() instanceof WidgetBase widget) {
                widget.visibility(query.isEmpty() || row.getValue().contains(query)
                        ? Visibility.VISIBLE : Visibility.COLLAPSED);
            }
        }
        sections.forEach((name, parts) -> {
            Widget body = parts.get(1);
            boolean found = query.isEmpty() || searchable.entrySet().stream()
                    .anyMatch(row -> row.getKey().parent() == body && row.getValue().contains(query));
            show(parts.get(0), found);
            show(body, found && (!query.isEmpty() || !collapsed.contains(collapseKey(name)))); // найденное видно и в свёрнутой группе
        });
    }

    /**
     * Группа свойств с заголовком-переключателем; свёрнутые группы запоминаются между перестроениями.
     */
    private void addGroup(EditorSession session, String category, List<Inspector.PropertyView> properties) {
        addGroup(session, category, properties, null);
    }

    private String collapseKey(String category) {
        // Раскладка Grid и одноимённая часть графа сворачиваются независимо.
        return category.equals("Grid") && !partPreview.parts().contains(StylePart.GRAPH_GRID) ? "Grid layout" : category;
    }

    private void addGroup(EditorSession session, String category, List<Inspector.PropertyView> properties, Widget first) {
        VBox body = new VBox();
        body.spacing(3.0f);
        body.layout(style -> style.widthPercent(100.0f).flexShrink(0.0f).padding(0.0f, 1.0f, 0.0f, 6.0f));
        String key = collapseKey(category);
        SectionHeader header = new SectionHeader((collapsed.contains(key) ? "▸ " : "▾ ") + category);
        header.id("inspector.group." + category);
        header.onClick(click -> {
            boolean now = collapsed.add(key);
            if (!now) collapsed.remove(key);
            header.text((now ? "▸ " : "▾ ") + category);
            body.visibility(now ? Visibility.COLLAPSED : Visibility.VISIBLE);
        });
        content.addChild(header);
        if (first != null) body.addChild(first);
        if (category.equals(TYPOGRAPHY)) {
            if (!several()) textStyles(session, body);
            context().service(ContentBrowser.class).ifPresent(browser -> fontPreview(session, body, browser));
        }
        Map<String, Inspector.PropertyView> byName = new LinkedHashMap<>();
        // При выборе фона по умолчанию редактор скрывает поля, но их источники остаются полезны.
        if (category.equals(BACKGROUND) && partPreview.available()) {
            for (String name : List.of("backgroundVisible", "background")) {
                if (properties.stream().anyMatch(p -> p.name().equals(name))) continue;
                Label source = sourceLabel(name);
                if (source == null) continue;
                body.addChild(source);
                searchable.put(source, name.toLowerCase());
            }
        }
        for (Inspector.PropertyView property : properties) byName.put(property.name(), property);
        Set<String> done = new HashSet<>();
        for (Inspector.PropertyView property : properties) {
            if (!done.add(property.name())) continue;
            // Имя привязки и кнопка ключа в половину строки не влезают: такая пара показывается двумя полными строками.
            Pair pair = PAIRS.stream().filter(candidate -> candidate.first().equals(property.name())
                    && byName.containsKey(candidate.second()) && !bound(candidate)
                    && !componentView.animation().active()).findFirst().orElse(null);
            if (pair == null) {
                addRow(session, property, body);
            } else {
                done.add(pair.second());
                addPair(session, pair, property, byName.get(pair.second()), body);
            }
        }
        body.visibility(collapsed.contains(key) ? Visibility.COLLAPSED : Visibility.VISIBLE);
        body.applyQueuedMutations();
        content.addChild(body);
        sections.put(category, List.of(header, body));
    }

    /** Подменяем только класс типографики. Пользовательские классы, привязки и локальные настройки оставляем. */
    private void textStyles(EditorSession session, VBox body) {
        var pack = context().service(StylePackPanel.class).map(StylePackPanel::selected).orElse(null);
        if (pack == null) return;
        var rules = pack.styles().values().stream().filter(StylePackDocument::textStyle).toList();
        if (rules.isEmpty()) return;
        var node = shown;
        var choice = StylePackDocument.textChoice(pack, node);
        if (choice == null) return;
        var names = new ArrayList<String>();
        names.add("(none)");
        for (var rule : rules) names.add(rule.id());
        String selected = choice.selected().isEmpty() ? names.get(0) : choice.selected();
        var picker = StyleFields.choice("inspector.textStyle", names, selected,
                next -> choice.apply(session, node, next.equals(names.get(0)) ? "" : next));
        var row = StyleFields.row("Text style", picker);
        body.addChild(row);
        searchable.put(row, "typography text style class");
    }

    private void fontPreview(EditorSession session, VBox body, ContentBrowser browser) {
        var line = propertyRow();
        var sample = new Label("Aa Яя 0123");
        sample.id("inspector.font.sample");
        sample.wrap(false);
        sample.layout(s -> s.width(10).minWidth(0).flexGrow(1).height(22));
        sample.fontSize(14);
        String id = shown.attributeText("font", "");
        if (id.isBlank() && session.previewWidget(shown) instanceof WidgetBase base) {
            var fonts = base.explainStyle(dev.sixik.unigui.api.style.StyleKeys.TEXT_FONT, base.activeState());
            if (!fonts.isEmpty()) id = (String) fonts.get(0).value();
        }
        if (!id.isBlank() && !id.startsWith("{")) {
            try {
                var face = context().require(Project.class).font(id);
                if (face == null) face = dev.sixik.unigui.api.text.Fonts.global().find(id);
                if (face == null && session.previewWidget(shown) instanceof dev.sixik.unigui.api.text.FontTarget target)
                    face = target.fontFace();
                sample.fontFace(face);
                if (face instanceof dev.sixik.unigui.impl.text.AwtFontFace awt
                        && awt.source().canDisplayUpTo("АБВГДЕЁЖЗИЙКЛМНОПРСТУФХЦЧШЩЪЫЬЭЮЯабвгдеёжзийклмнопрстуфхцчшщъыьэюя") >= 0) {
                    sample.text("Aa 0123");
                    var hint = EditorStyles.caption("Some Cyrillic letters are missing.").wrap(true);
                    hint.id("inspector.font.coverage");
                    hint.color(EditorStyles.WARNING_YELLOW);
                    body.addChild(hint);
                    searchable.put(hint, "typography font cyrillic");
                }
                if (face == null) sample.text("Missing font").color(EditorStyles.ERROR_RED);
            } catch (IllegalArgumentException invalid) {
                sample.text("Invalid font").color(EditorStyles.ERROR_RED);
            }
        }
        line.addChild(sample);
        var add = new ToolButton(EditorIcons.PLUS, "Import font", ToolButton.Variant.SOLID);
        add.id("inspector.font.import");
        add.onClick(event -> {
            context().commands().run(DocumentEditor.OPEN_PANEL + UiEditor.CONTENT, context());
            browser.show(PackFonts.FOLDER);
        });
        line.addChild(add);
        line.applyQueuedMutations();
        body.addChild(line);
        searchable.put(line, "typography font import");
    }

    private boolean bound(Pair pair) {
        return shown != null && (resourceReference(shown, pair.first()) || resourceReference(shown, pair.second())
                || Promotions.binding(shown, pair.first()).isPresent()
                || Promotions.binding(shown, pair.second()).isPresent());
    }

    private static boolean resourceReference(UiNode node, String name) {
        return node != null && node.property(name).map(property -> property.value() instanceof UiValue.Extension use
                && use.name().local().equals("StaticResource")).orElse(false);
    }

    private static boolean dataBound(UiNode node, String name) {
        return node != null && node.property(name).map(property -> property.value() instanceof UiValue.Extension use
                && use.name().local().equals("Binding")).orElse(false);
    }

    /** Удаление атрибута отдельно от набора текста. Унаследованный Setter снова применяется загрузчиком. */
    static boolean resetPart(EditorSession session, UiNode node, String name) {
        if (node == null || node.property(name).isEmpty() || dataBound(node, name)
                || Promotions.binding(node, name).isPresent()) return false;
        return session.apply(Edits.removeProperty(node, name));
    }

    private Label sourceLabel(String name) {
        Label source = partPreview.source(name);
        if (source != null) ContextMenus.onSecondaryClick(source, context(), () -> declarations(name));
        return source;
    }

    List<ContextMenus.Entry> declarations(String name) {
        List<ContextMenus.Entry> entries = new ArrayList<>();
        UiNode node = shown;
        if (node == null) return entries;
        if (node.property(name).isPresent()) {
            entries.add(ContextMenus.Entry.of("Go to " + name, () -> revealDeclaration(node, name)));
        }
        if (name.equals("backgroundVisible") && node.property("backgroundKind").isPresent()) {
            entries.add(ContextMenus.Entry.of("Go to backgroundKind", () -> revealDeclaration(node, "backgroundKind")));
        }
        for (String selector : List.of("style", "class", "styleClass")) {
            if (node.property(selector).isPresent()) {
                entries.add(ContextMenus.Entry.of("Go to " + selector, () -> revealDeclaration(node, selector)));
            }
        }
        var setter = partPreview.setter(name);
        if (setter != null) {
            entries.add(ContextMenus.Entry.of("Go to Style " + setter.style(),
                    () -> revealDeclaration(setter.setter(), "Value")));
        }
        return entries;
    }

    private void revealDeclaration(UiNode node, String name) {
        session().flatMap(session -> NodePath.find(session.document(), node)).ifPresent(path -> {
            context().service(DocumentModes.class).ifPresent(modes -> modes.show(DocumentModes.Mode.XAML));
            context().events().post(new CodePanel.Declaration(path, name));
        });
    }

    private void addRow(EditorSession session, Inspector.PropertyView property, VBox into) {
        if (property.name().equals("text") && !several() && session.schema().type(shown.type())
                .map(type -> TextRuns.supported(type.javaType())).orElse(false)) {
            var node = shown;
            var plain = RichTextDraft.plainProperty(node);
            var rich = TextRuns.property(node);
            if (rich != null || plain == null || plain.value() instanceof UiValue.Literal) {
                String fallback = Objects.toString(property.styleValue(), "");
                var button = new ToolButton(EditorIcons.STYLE, "Edit rich text", ToolButton.Variant.SOLID);
                button.id("inspector.richText");
                button.layout(s -> s.widthPercent(100));
                if (rich != null) {
                    try {
                        var runs = TextRuns.parse(node, rich);
                        String text = runs.text().replace('\n', ' ');
                        var summary = StyleFields.hint(text.codePointCount(0, text.length()) <= 80
                                ? text : text.substring(0, text.offsetByCodePoints(0, 80)) + "…");
                        summary.id("inspector.richText.summary");
                        into.addChild(summary);
                        searchable.put(summary, "text rich text");
                    } catch (IllegalArgumentException invalid) {
                        button.text("Fix RichText in XAML");
                        button.enabled(false);
                    }
                }
                button.onClick(click -> RichTextEditor.open(context(), session, node, fallback, componentView));
                into.addChild(button);
                searchable.put(button, "text rich text font color");
                if (rich != null) return;
            }
        }
        HBox row = propertyRow();
        row.addChild(rowLabel(property.displayName(), property.valueText() != null));
        boolean bindable = !several();
        boolean event = action(property) && !commands.contains(property.name()) && (property.valueText() == null
                || Promotions.raised(shown, property.name()).isPresent());
        row.addChild(event ? eventEditor(session, property, row) : editor(session, property, row));
        // Пока правят анимацию, место кнопки Bind занимает ключ: строка узкая, а нужны они в разное время.
        Widget key = action(property) ? null : keyButton(property.name()).orElse(null);
        if (key != null) row.addChild(key);
        else if (bindable && !action(property) && (Promotions.supported(session, shown, property.name())
                || Promotions.binding(shown, property.name()).isPresent())) row.addChild(bindButton(property.name()));
        row.applyQueuedMutations();
        acceptDrop(row, property.name());
        into.addChild(row);
        // Имя свойства ищется тоже: в группе фона строки названы коротко.
        searchable.put(row, (property.displayName() + " " + property.name()).toLowerCase());
        Label source = sourceLabel(property.name());
        if (source != null) {
            into.addChild(source);
            searchable.put(source, searchable.get(row));
        }
        into.addChild(problemLabel(property));
    }

    /**
     * Две связанные величины в одной строке: X и Y, ширина и высота.
     */
    private void addPair(EditorSession session, Pair pair, Inspector.PropertyView first, Inspector.PropertyView second,
                         VBox into) {
        HBox row = propertyRow();
        row.addChild(rowLabel(pair.title(), first.valueText() != null || second.valueText() != null));
        row.addChild(cell(session, first, pair.firstMark()));
        row.addChild(cell(session, second, pair.secondMark()));
        row.applyQueuedMutations();
        into.addChild(row);
        searchable.put(row, (pair.title() + " " + first.displayName() + " " + second.displayName()).toLowerCase());
        into.addChild(problemLabel(first));
        into.addChild(problemLabel(second));
    }

    private HBox cell(EditorSession session, Inspector.PropertyView property, String mark) {
        HBox cell = new HBox();
        cell.spacing(3.0f);
        cell.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        Label prefix = EditorStyles.caption(mark);
        prefix.layout(style -> style.width(9.0f).height(EditorStyles.ROW_HEIGHT).flexShrink(0.0f));
        cell.addChild(prefix);
        cell.addChild(editor(session, property, cell));
        cell.applyQueuedMutations();
        acceptDrop(cell, property.name());
        return cell;
    }

    /**
     * Запись контракта, брошенная на строку, привязывается к свойству: значение к значению, событие к действию.
     */
    private void acceptDrop(HBox row, String property) {
        DropController.attach(row).accepts(ContractPanel.PAYLOAD_TYPE)
                .onDrop(event -> dropped(event.payload().data(ComponentView.Entry.class), property));
    }

    /**
     * Привязывает свойство выбранного узла к записи контракта.
     *
     * @param entry    запись
     * @param property имя свойства
     * @return {@code true}, если привязано
     */
    boolean dropped(ComponentView.Entry entry, String property) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null || entry == null || several()) return false;
        boolean done = switch (entry.kind()) {
            case "Param" -> Promotions.bind(session, shown, property, Promotions.Kind.PARAM, entry.name());
            case "Var" -> Promotions.bind(session, shown, property, Promotions.Kind.VARIABLE, entry.name());
            case ComponentView.FUNCTION ->
                    Promotions.bind(session, shown, property, Promotions.Kind.FUNCTION, entry.name());
            case "Event" -> Promotions.raise(session, shown, property, entry.name());
            default -> false;
        };
        if (!done) {
            Label message = problems.get(property);
            if (message != null) show(message, "'" + entry.name() + "' does not fit this property.");
        }
        return done;
    }

    private Label problemLabel(Inspector.PropertyView property) {
        Label problem = new Label("");
        problem.color(EditorStyles.ERROR_RED);
        problem.layout(style -> style.margin(LABEL_WIDTH + 4.0f, 0.0f, 0.0f, 0.0f));
        show(problem, property.problem());
        problems.put(property.name(), problem);
        return problem;
    }

    /**
     * Поле значения по виду свойства; «Очистить» живёт в контекстном меню строки.
     */
    private Widget editor(EditorSession session, Inspector.PropertyView property, HBox row) {
        String bound = shown == null ? null : Promotions.binding(shown, property.name()).orElse(null);
        if (bound != null) return boundEditor(session, property, row, bound);
        boolean linkedResource = resourceReference(shown, property.name());
        if (linkedResource || (property.name().equals("text") || partPreview.group(property.name()) != null || StateBackgroundRows.owner(property.name()) != null)
                && dataBound(shown, property.name())) {
            // Значение приходит из модели. Изменение каналов RGBA не должно заменять привязку литералом.
            var link = new ToolButton(EditorIcons.CODE, property.valueText(), ToolButton.Variant.SOLID).alignStart();
            link.id("inspector.binding." + property.name());
            link.layout(s -> s.width(10).flexGrow(1).minWidth(0).height(EditorStyles.ROW_HEIGHT));
            link.onClick(event -> revealDeclaration(shown, property.name()));
            ContextMenus.onSecondaryClick(row, context(), () -> linkedResource
                    ? rowMenu(session, property, () -> resetPart(session, shown, property.name()))
                    : declarations(property.name()));
            return link;
        }
        ValueEditing.Editor spec = ValueEditing.editorFor(property,
                context().service(ResourceCatalog.class).orElse(ResourceCatalog.NONE));
        Widget editor;
        Runnable clear;
        if (!property.options().isEmpty()) {
            // Перечисления и логические свойства выбираются из списка, а не печатаются: опечатка невозможна.
            // У списка всегда есть выбранный пункт, поэтому «не задано» — отдельный первый пункт.
            ComboBox combo = choice(session, property, property.options());
            combo.id("inspector.choice." + property.name());
            combos.put(property.name(), combo);
            editor = combo;
            clear = () -> {
                combo.silentSelectedIndex(0);
                commit(session, property.name(), "");
            };
        } else if (property.name().equals("font") && spec instanceof ValueEditing.Resource resource) {
            var fonts = new LinkedHashSet<String>();
            for (String id : resource.candidates()) if (PackFonts.supported(id)) fonts.add(id);
            fonts.addAll(dev.sixik.unigui.impl.text.DefaultFontRegistry.global().faces().keySet());
            if (property.set() && !property.valueText().startsWith("{")) fonts.add(property.valueText());
            ComboBox combo = choice(session, property, List.copyOf(fonts));
            combo.id("inspector.resource.font");
            combos.put("font", combo);
            DropController.attach(combo).accepts(DropActions.FONT_TYPE).onDrop(event -> {
                if (event.payload().data() instanceof String id && fonts.contains(id))
                    combo.selectedIndex(combo.items().indexOf(id));
            });
            editor = combo;
            clear = () -> commit(session, "font", "");
        } else if (ValueEditing.assetOf(property.name(), spec).isPresent()) {
            AssetField asset = new AssetField(context(), "inspector.resource." + property.name(),
                    ValueEditing.assetOf(property.name(), spec).get(), property.valueText(),
                    property.fallbackValue() == null || property.fallbackValue().isBlank() ? "None" : property.fallbackValue(),
                    next -> commitAsset(session, property, spec, next));
            editor = asset;
            clear = () -> {
                asset.value("");
                commit(session, property.name(), "");
            };
        } else if (spec instanceof ValueEditing.Resource resource && !resource.candidates().isEmpty()) {
            ComboBox combo = choice(session, property, resource.candidates());
            combo.id("inspector.resource." + property.name());
            combos.put(property.name(), combo);
            editor = combo;
            clear = () -> {
                combo.silentSelectedIndex(0);
                commit(session, property.name(), "");
            };
        } else if (spec instanceof ValueEditing.Color) {
            VBox color = colorEditor(session, property, spec);
            editor = color;
            clear = () -> commit(session, property.name(), "");
        } else if (spec instanceof ValueEditing.Insets) {
            HBox insets = insetsEditor(session, property, spec);
            editor = insets;
            clear = () -> commit(session, property.name(), "");
        } else {
            TextField field = new TextField(property.valueText() == null ? "" : property.valueText());
            boolean narrow = spec instanceof ValueEditing.Number && MIXED.equals(property.defaultValue());
            field.placeholder(narrow ? MIXED_SHORT : property.fallbackValue());
            if (partPreview.group(property.name()) != null) partPreview.onDefault(property.name(), field::placeholder);
            field.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
            field.onTextChanged(event -> {
                if (!syncing) commitTyped(session, property, spec, field.text());
            });
            field.id((spec instanceof ValueEditing.Number ? "inspector.number." : "inspector.text.") + property.name());
            fields.put(property.name(), field);
            editor = field;
            clear = () -> field.text("");
        }
        ContextMenus.onSecondaryClick(row, context(), () -> rowMenu(session, property, clear));
        return editor;
    }

    /**
     * Меню строки: сброс значения, превращение свойства в значение контракта и связь действия с графом.
     */
    private List<ContextMenus.Entry> rowMenu(EditorSession session, Inspector.PropertyView property, Runnable clear) {
        List<ContextMenus.Entry> entries = new ArrayList<>();
        if (several()) {
            entries.add(ContextMenus.Entry.of("Clear", group.stream().anyMatch(
                    node -> node.attributeText(property.name()).isPresent()), () -> {
                commit(session, property.name(), "");
                rebuild();
            }));
            return entries;
        }
        AnimationRecorder recorder = recorder().orElse(null);
        if (recorder != null && componentView.animation().recording() && recorder.property(shown, property.name()).isPresent()) {
            boolean here = recorder.track(shown, property.name())
                    .flatMap(track -> track.key(componentView.animation().time())).isPresent();
            UiNode node = shown;
            entries.add(ContextMenus.Entry.of(here ? "Remove Key" : "Add Key", () -> recorder.toggle(node, property.name())));
        } else {
            boolean part = partPreview.group(property.name()) != null;
            entries.add(ContextMenus.Entry.of("Clear", shown != null && shown.attributeText(property.name()).isPresent(),
                    part ? () -> resetPart(session, shown, property.name()) : clear));
            if (part) entries.addAll(declarations(property.name()));
        }
        List<ContextMenus.Entry> binding = action(property) ? List.of() : bindMenu(property.name());
        if (!binding.isEmpty()) {
            entries.add(ContextMenus.Entry.separator());
            entries.addAll(binding);
        }
        if (shown != null && Promotions.canHandle(session, shown, property.name())) {
            entries.add(ContextMenus.Entry.separator());
            entries.add(ContextMenus.Entry.of("Handle in Graph", () -> handle(property.name())));
        }
        return entries;
    }

    /**
     * Значение теперь приходит из контракта: вместо поля показывается ссылка на него.
     */
    private Widget boundEditor(EditorSession session, Inspector.PropertyView property, HBox row, String name) {
        ToolButton link = new ToolButton(EditorIcons.GRAPH, name, ToolButton.Variant.SOLID).alignStart()
                .iconColor(EditorStyles.INFO_BLUE);
        link.id("inspector.bound." + property.name());
        link.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f)
                .height(EditorStyles.ROW_HEIGHT));
        link.onClick(click -> showBinding(property.name()));
        ContextMenus.onSecondaryClick(row, context(), () -> bindMenu(property.name()));
        return link;
    }

    /**
     * Показывает запись контракта, к которой привязано свойство.
     */
    private void showBinding(String property) {
        EditorSession session = session().orElse(null);
        Promotions.Kind kind = shown == null ? null : Promotions.bindingKind(shown, property).orElse(null);
        if (session == null || kind == null) return;
        ComponentView.Entry entry = new ComponentView.Entry(kind.element(), Promotions.binding(shown, property).orElseThrow());
        session.select((UiNode) null);
        componentView.entry(entry);
    }

    /**
     * Кнопка Bind в конце строки: список значений, к которым можно привязать свойство.
     */
    private Widget bindButton(String property) {
        ToolButton bind = new ToolButton(EditorIcons.LINK, "Bind")
                .iconColor(Promotions.binding(shown, property).isPresent() ? EditorStyles.INFO_BLUE : EditorStyles.TEXT_MUTED);
        bind.id("inspector.bind." + property);
        bind.layout(style -> style.size(16.0f, EditorStyles.ROW_HEIGHT).flexShrink(0.0f));
        bind.onClick(click -> {
            var bounds = bind.layoutBounds();
            ContextMenus.open(context(), bounds.x(), bounds.y() + bounds.height() + 2.0f, bindMenu(property));
        });
        return bind;
    }

    /**
     * Варианты привязки свойства выбранного виджета.
     *
     * @param property имя свойства
     * @return новая переменная или параметр, подходящие записи контракта, а у привязанного — переход и снятие привязки
     */
    List<ContextMenus.Entry> bindMenu(String property) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return List.of();
        UiNode node = shown;
        List<ContextMenus.Entry> entries = new ArrayList<>();
        String bound = Promotions.binding(node, property).orElse(null);
        if (bound != null) {
            entries.add(ContextMenus.Entry.of("Go to " + bound, () -> showBinding(property)));
            entries.add(ContextMenus.Entry.of("Remove binding", () -> Promotions.unbind(session, node, property)));
        } else if (Promotions.supported(session, node, property)) {
            entries.add(ContextMenus.Entry.of("Promote to Variable", () -> promote(property, Promotions.Kind.VARIABLE)));
            if (Promotions.isText(session, node, property)) {
                entries.add(ContextMenus.Entry.of("Promote to Number Variable", () -> Promotions.promote(session, node,
                        property, Promotions.Kind.VARIABLE, ParamType.INT)));
            }
            entries.add(ContextMenus.Entry.of("Promote to Parameter", () -> promote(property, Promotions.Kind.PARAM)));
            entries.add(ContextMenus.Entry.of("Create Function", () -> createFunction(property)));
        }
        List<ContextMenus.Entry> existing = new ArrayList<>();
        for (Promotions.Kind kind : List.of(Promotions.Kind.VARIABLE, Promotions.Kind.PARAM, Promotions.Kind.FUNCTION)) {
            for (String name : Promotions.candidates(session, node, property, kind)) {
                if (name.equals(bound)) continue;
                existing.add(ContextMenus.Entry.of(name, () -> Promotions.bind(session, node, property, kind, name)));
            }
        }
        if (!entries.isEmpty() && !existing.isEmpty()) entries.add(ContextMenus.Entry.separator());
        entries.addAll(existing);
        return entries;
    }

    /**
     * Действие виджета: зелёный плюс создаёт обработчик в графе, а у готового кнопка ведёт к его ноде.
     */
    private Widget eventEditor(EditorSession session, Inspector.PropertyView property, HBox row) {
        String event = Promotions.raised(shown, property.name()).orElse(null);
        ToolButton button = event == null
                ? new ToolButton(EditorIcons.PLUS, "", ToolButton.Variant.SOLID).iconColor(EditorStyles.PLAY_GREEN)
                : new ToolButton(EditorIcons.BOLT, event, ToolButton.Variant.SOLID).alignStart().iconColor(EditorStyles.INFO_BLUE);
        button.id("inspector.event." + property.name());
        button.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f)
                .height(EditorStyles.ROW_HEIGHT));
        button.onClick(click -> handle(property.name()));
        ContextMenus.onSecondaryClick(row, context(), () -> eventMenu(session, property.name()));
        return button;
    }

    private List<ContextMenus.Entry> eventMenu(EditorSession session, String property) {
        boolean raised = Promotions.raised(shown, property).isPresent();
        List<ContextMenus.Entry> entries = new ArrayList<>();
        entries.add(ContextMenus.Entry.of(raised ? "Show in Graph" : "Handle in Graph", () -> handle(property)));
        if (raised) {
            entries.add(ContextMenus.Entry.of("Disconnect", () -> session.apply(Edits.removeProperty(shown, property))));
        } else {
            entries.add(ContextMenus.Entry.of("Run a Game Command", () -> {
                commands.add(property);
                rebuild();
            }));
        }
        return entries;
    }

    /**
     * Превращает свойство выбранного узла в значение контракта.
     *
     * @param property имя свойства
     * @param kind     параметр или переменная
     * @return {@code true}, если превращено
     */
    boolean promote(String property, Promotions.Kind kind) {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return false;
        var parameter = shaderParameters.get(property);
        if (parameter != null) {
            // Тип и значение по умолчанию параметра шейдера знает граф, а не схема.
            return Promotions.promote(session, shown, property, kind, ShaderParameterRows.contractType(parameter.type()),
                    parameter.defaultValue()).isPresent();
        }
        return Promotions.promote(session, shown, property, kind).isPresent();
    }

    /**
     * Создаёт функцию, результат которой показывает свойство, и открывает её граф.
     *
     * @param property имя свойства
     * @return {@code true}, если функция создана
     */
    boolean createFunction(String property) {
        EditorSession session = session().orElse(null);
        String name = session == null || shown == null ? null
                : Promotions.function(session, shown, property).orElse(null);
        if (name == null) return false;
        GraphPanel.show(context(), componentView, name, "result");
        return true;
    }

    /**
     * Открывает в графе обработчик действия выбранного виджета; если его ещё нет, создаёт.
     *
     * @param property имя действия, например {@code onClick}
     * @return {@code true}, если обработчик показан
     */
    boolean handle(String property) {
        EditorSession session = session().orElse(null);
        String node = session == null || shown == null ? null
                : Promotions.handler(session, shown, property).orElse(null);
        if (node == null) return false;
        GraphPanel.show(context(), componentView, node);
        return true;
    }

    /**
     * @param property имя свойства
     * @return подписи пунктов меню строки; нужно тестам
     */
    List<String> menuOf(String property) {
        EditorSession session = session().orElse(null);
        Inspector.PropertyView view = Inspector.inspect(session.schema(), shown).properties().stream()
                .filter(candidate -> candidate.name().equals(property)).findFirst().orElseThrow();
        boolean event = action(view) && (view.valueText() == null || Promotions.raised(shown, property).isPresent());
        return (event ? eventMenu(session, property) : rowMenu(session, view, () -> {
        })).stream().map(ContextMenus.Entry::title)
                .filter(Objects::nonNull).toList();
    }

    /**
     * Список значений с первым пунктом «не задано».
     */
    private ComboBox choice(EditorSession session, Inspector.PropertyView property, List<String> options) {
        ComboBox combo = new ComboBox();
        List<String> items = new ArrayList<>();
        String unset = property.styleValue() == null ? NOT_SET : property.styleValue() + " (style)";
        items.add(MIXED.equals(property.defaultValue()) ? MIXED : unset);
        if (property.set() && property.valueText().startsWith("{")) items.add(property.valueText());
        items.addAll(options);
        combo.items(items);
        combo.silentSelectedIndex(property.valueText() == null ? 0 : Math.max(0, items.indexOf(property.valueText())));
        combo.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        combo.onSelectionChanged(event -> {
            int index = combo.selectedIndex();
            if (syncing || index < 0) return;
            commit(session, property.name(), index == 0 ? "" : items.get(index));
        });
        return combo;
    }

    private void syncChannels(TextField[] fields, ValueEditing.ColorValue color) {
        boolean wasSyncing = syncing;
        syncing = true;
        try {
            fields[0].text(Integer.toString(color.red()));
            fields[1].text(Integer.toString(color.green()));
            fields[2].text(Integer.toString(color.blue()));
            fields[3].text(Integer.toString(color.alpha()));
        } finally {
            syncing = wasSyncing;
        }
    }

    /**
     * Цвет: образец, который открывает палитру, шестнадцатеричная запись и четыре канала 0–255.
     */
    private VBox colorEditor(EditorSession session, Inspector.PropertyView property, ValueEditing.Editor spec) {
        VBox box = new VBox();
        box.spacing(2.0f);
        box.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        ValueEditing.ColorValue start = null;
        try {
            // Пустое поле показывает цвет, которым виджет рисуется сейчас, а не чёрный.
            String text = property.valueText() != null ? property.valueText() : property.fallbackValue();
            if (text != null && !text.isBlank()) start = ValueEditing.ColorValue.parse(text);
        } catch (IllegalArgumentException notAColor) {
            start = null; // привязка или нестандартная запись: редактируется как текст
        }
        TextField hex = new TextField(property.valueText() == null ? "" : property.valueText());
        hex.id("inspector.color." + property.name());
        hex.placeholder(property.fallbackValue());
        hex.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f));
        fields.put(property.name(), hex);

        ColorSwatch swatch = new ColorSwatch("inspector.color." + property.name() + ".pick", hex, property.fallbackValue());

        HBox channels = new HBox();
        channels.spacing(2.0f);
        TextField[] fieldsRgba = new TextField[4];
        String[] names = {"r", "g", "b", "a"};
        for (int i = 0; i < 4; i++) {
            int value = start == null ? (i == 3 ? 255 : 0) : new int[]{start.red(), start.green(), start.blue(), start.alpha()}[i];
            TextField channel = new TextField(Integer.toString(value));
            channel.id("inspector.color." + property.name() + "." + names[i]);
            channel.layout(style -> style.width(10.0f).flexGrow(1.0f).flexShrink(1.0f).minWidth(0.0f));
            fieldsRgba[i] = channel;
            channels.addChild(channel);
        }
        channels.applyQueuedMutations();

        if (partPreview.group(property.name()) != null) {
            partPreview.onDefault(property.name(), value -> {
                if (!hex.text().isBlank() || value.isBlank()) return;
                var color = ValueEditing.ColorValue.parse(value);
                hex.placeholder(value);
                swatch.fallback(color);
                syncChannels(fieldsRgba, color);
            });
        }
        hex.onTextChanged(event -> {
            if (syncing) return;
            commitTyped(session, property, spec, hex.text());
            try {
                syncChannels(fieldsRgba, ValueEditing.ColorValue.parse(hex.text()));
            } catch (IllegalArgumentException invalid) {
                // каналы ждут, пока цвет допишут
            }
        });
        for (int i = 0; i < 4; i++) {
            char channel = names[i].charAt(0);
            TextField source = fieldsRgba[i];
            source.onTextChanged(event -> {
                if (syncing) return;
                int number;
                try {
                    number = Integer.parseInt(source.text().trim());
                } catch (NumberFormatException failure) {
                    return;
                }
                ValueEditing.ColorValue base;
                try {
                    base = ValueEditing.ColorValue.parse(hex.text().isBlank() ? hex.placeholder() : hex.text());
                } catch (IllegalArgumentException failure) {
                    base = ValueEditing.ColorValue.parse("#000000");
                }
                String next = base.with(channel, number).format();
                syncing = true;
                try {
                    hex.text(next);
                } finally {
                    syncing = false;
                }
                commitTyped(session, property, spec, next);
            });
        }
        HBox top = new HBox();
        top.spacing(4.0f);
        top.addChild(swatch.widget());
        top.addChild(hex);
        top.applyQueuedMutations();
        box.addChild(top);
        box.addChild(channels);
        box.applyQueuedMutations();
        return box;
    }

    /**
     * Отступы: четыре поля — верх, право, низ, лево.
     */
    private HBox insetsEditor(EditorSession session, Inspector.PropertyView property, ValueEditing.Editor spec) {
        HBox box = new HBox();
        box.spacing(2.0f);
        box.layout(style -> style.flexGrow(1.0f).flexShrink(1.0f).width(10.0f).minWidth(0.0f));
        boolean mixed = MIXED.equals(property.defaultValue());
        double[] values = mixed ? insets(session, shown, property.name())
                : insets(property.set() ? property.valueText() : property.styleValue());
        List<double[]> others = mixed ? group.stream().filter(node -> node != shown)
                .map(node -> insets(session, node, property.name())).toList() : List.of();
        String[] names = {"top", "right", "bottom", "left"};
        TextField[] cells = new TextField[4];
        for (int i = 0; i < 4; i++) {
            int side = i;
            double value = values[i];
            boolean differs = others.stream().anyMatch(other -> other[side] != value);
            TextField cell = new TextField(differs ? ""
                    : ValueEditing.normalize(new ValueEditing.Number(false), Double.toString(value)));
            cell.id("inspector.insets." + property.name() + "." + names[i]);
            cell.placeholder(differs ? MIXED_SHORT : names[i].substring(0, 1).toUpperCase());
            cell.layout(style -> style.width(10.0f).flexGrow(1.0f).flexShrink(1.0f).minWidth(0.0f));
            cells[i] = cell;
            box.addChild(cell);
        }
        for (int changed = 0; changed < 4; changed++) {
            TextField cell = cells[changed];
            int side = changed;
            cell.onTextChanged(event -> {
                if (syncing) return;
                if (several()) {
                    // У каждого виджета меняется только эта сторона, остальные остаются его собственными.
                    try {
                        double value = cell.text().isBlank() ? 0.0 : Double.parseDouble(cell.text().trim());
                        commit(session, property.name(), node -> {
                            double[] own = insets(session, node, property.name());
                            own[side] = value;
                            return new ValueEditing.InsetsValue(own[0], own[1], own[2], own[3]).format();
                        });
                    } catch (NumberFormatException failure) {
                        Label message = problems.get(property.name());
                        if (message != null) show(message, "Insets are four numbers.");
                    }
                    return;
                }
                double[] parsed = new double[4];
                try {
                    for (int i = 0; i < 4; i++) {
                        parsed[i] = cells[i].text().isBlank() ? 0.0 : Double.parseDouble(cells[i].text().trim());
                    }
                } catch (NumberFormatException failure) {
                    Label message = problems.get(property.name());
                    if (message != null) show(message, "Insets are four numbers.");
                    return;
                }
                commitTyped(session, property, spec,
                        new ValueEditing.InsetsValue(parsed[0], parsed[1], parsed[2], parsed[3]).format());
            });
        }
        box.applyQueuedMutations();
        return box;
    }

    /**
     * Значение приводится к канонической записи; если оно не подходит, причина показывается под полем.
     */
    private void commitTyped(EditorSession session, Inspector.PropertyView property, ValueEditing.Editor spec, String text) {
        String normalized;
        try {
            normalized = ValueEditing.normalize(spec, text);
        } catch (IllegalArgumentException failure) {
            Label message = problems.get(property.name());
            if (message != null) show(message, failure.getMessage());
            return;
        }
        commit(session, property.name(), normalized);
    }

    private void commitAsset(EditorSession session, Inspector.PropertyView property, ValueEditing.Editor spec, String id) {
        UiNode node = shown;
        String name = property.name();
        if (id.isEmpty() || node == null || componentView.animation().recording()) {
            commit(session, name, id);
            return;
        }
        try {
            ValueEditing.normalize(spec, id);
        } catch (IllegalArgumentException failure) {
            Label message = problems.get(name);
            if (message != null) show(message, failure.getMessage());
            return;
        }
        pendingBackground = null;
        session.apply(forAll(each -> assetEdit(session, each, name, id))); // вместе с картинкой меняются поля её размера: панель пересобирается
    }

    private void commit(EditorSession session, String name, String text) {
        UiNode node = shown;
        if (node == null) return;
        AnimationRecorder recorder = componentView.animation().recording() ? recorder().orElse(null) : null;
        if (!several() && recorder != null && recorder.property(node, name).isPresent()) {
            record(recorder, node, name, text);
            return;
        }
        if (text.isBlank() && group.stream().allMatch(each -> each.attributeText(name).isEmpty())) return;
        apply(session, name, forAll(each -> text.isBlank() ? Edits.removeProperty(each, name)
                : exclusiveBackground(each, name, Edits.setProperty(each, name, text))), several() && !text.isBlank());
    }

    /**
     * Ставит каждому выбранному виджету своё значение одним шагом отмены.
     */
    private void commit(EditorSession session, String name, Function<UiNode, String> text) {
        if (shown != null) apply(session, name, forAll(node -> Edits.setProperty(node, name, text.apply(node))), true);
    }

    private void apply(EditorSession session, String name, Edit edit, boolean together) {
        if (!typed.equals(name)) typing = new Object();
        typed = name;
        applying = true;
        try {
            // Each choice is a complete edit. Only continuous typing shares an undo step.
            Object gesture = combos.containsKey(name) ? new Object() : together ? typing : null;
            session.apply(edit, gesture);
        } finally {
            applying = false;
        }
        // Rebuild for choices that change the set of applicable controls. Keep text fields focused while typing.
        boolean layoutChoice = name.equals("position") || name.equals("viewMode");
        if (layoutChoice || name.equals("font") || name.equals("overflowMode")
                || (BackgroundRows.structural(name) && combos.containsKey(name))
                || name.equals(BackgroundRows.property(BackgroundRows.Type.SHADER))) rebuild();
        else refreshProblems();
    }

    /**
     * Значение становится ключом. Пустое поле — это середина набора: ключ убирают меню строки и кнопка ключа.
     */
    private void record(AnimationRecorder recorder, UiNode node, String name, String text) {
        if (text.isBlank()) {
            if (combos.containsKey(name)) rebuild(); // у списка середины набора нет: он снова показывает значение ключа
            return;
        }
        applying = true;
        try {
            if (!recorder.record(node, Map.of(name, text))) {
                var found = session().orElseThrow().diagnostics(EditorSession.Channel.EDIT);
                Label message = problems.get(name);
                if (message != null) show(message, found.isEmpty() ? "The key was rejected." : found.get(0).message());
                return;
            }
        } finally {
            applying = false;
        }
        // Запись могла дать виджету имя. Перестраивать поля нельзя: автор ещё печатает.
        String given = WidgetVariables.name(node).orElse("");
        if (nameField != null && !nameField.text().equals(given)) nameField.text(given);
        if (variableBox != null) variableBox.silentChecked(!given.isEmpty());
    }

    /**
     * @param property имя свойства
     * @return текст ошибки под строкой свойства; пусто, если строки нет или ошибки нет
     */
    String problemOf(String property) {
        Label label = problems.get(property);
        return label == null || label.text() == null ? "" : label.text();
    }

    /** Обновляет подписи ошибок под полями, не пересоздавая сами поля. */

    private void refreshProblems() {
        EditorSession session = session().orElse(null);
        if (session == null || shown == null) return;
        Inspector.Inspection inspection = Inspector.inspect(session.schema(), shown);
        for (Inspector.PropertyView property : inspection.properties()) {
            Label label = problems.get(property.name());
            if (label != null) show(label, property.problem());
        }
        String shader = shown.attributeText(BackgroundRows.property(BackgroundRows.Type.SHADER), "").trim();
        if (shader.isEmpty()) return;
        for (Inspector.PropertyView property : ShaderParameterRows.views(shown, shader,
                Assets.of(context()).shaderParameters(shader))) {
            Label label = problems.get(property.name());
            if (label != null) show(label, property.problem());
        }
    }

    /**
     * Свойства, которые показываются парой в одной строке: запись, заголовок и короткие подписи полей.
     */
    private record Pair(String first, String second, String title, String firstMark, String secondMark) {
    }
}
