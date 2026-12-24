package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.TextChange;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.Fonts;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.containers.ScrollView;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.display.RichTextView;
import dev.sixik.unigui.widgets.display.TextWidget;
import dev.sixik.unigui.impl.widget.TextStyle;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.WindowWidget;
import dev.sixik.unigui.widgets.interaction.ButtonBase;
import dev.sixik.unigui.widgets.interaction.ComboBox;
import dev.sixik.unigui.widgets.interaction.TextArea;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.TextRuns.Style;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.ValueEditing;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.pack.PackFonts;
import dev.sixik.unigui.xaml.project.Project;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;

import static dev.sixik.unigui.editor.ui.StyleFields.*;

/** Форматирование выделения в локальном черновике. Документ меняется только при подтверждении. */
final class RichTextEditor extends LinearBox {
    private final EditorSession session;
    private final UiNode node;
    private final Project project;
    private final RichTextDraft draft;
    private final WindowWidget window;
    private final OverlayLayer overlay;
    private final RichTextView preview = new RichTextView();
    private final TextStyle typography = new TextStyle();
    private final ComboBox font = EditorStyles.combo();
    private final TextField size = field("rich.size", "");
    private final TextField color = field("rich.color", "");
    private final Label status = EditorStyles.caption("");
    private final ToolButton undo = icon("rich.undo", EditorIcons.UNDO, "Undo", () -> history(true));
    private final ToolButton redo = icon("rich.redo", EditorIcons.REDO, "Redo", () -> history(false));
    private final ToolButton reset = button("rich.reset", "Clear formatting", this::reset);
    private final ToolButton apply = primary("rich.apply", EditorIcons.CHECK, "Apply", this::apply);
    private final TextArea input;
    private final LoadOptions options;
    private final RichTextInsert inserts;
    private RichTextDraft.State correction;
    private int start = -1;
    private int end = -1;
    private boolean syncing;
    private boolean invalidSize;
    private boolean invalidColor;
    private String problem;
    private float width;
    private float height;

    static void open(EditorContext context, EditorSession session, UiNode node, String fallback, ComponentView view) {
        var editor = new RichTextEditor(context, session, node, fallback, view);
        editor.overlay.addOverlay(editor.window);
        editor.overlay.applyQueuedMutations();
        editor.window.openModal();
        editor.center();
        editor.input.selectAll();
        editor.selection();
    }

    private RichTextEditor(EditorContext context, EditorSession session, UiNode node, String fallback, ComponentView view) {
        super(Orientation.VERTICAL);
        this.session = session;
        this.node = node;
        this.project = context.service(Project.class).orElse(null);
        overlay = context.require(OverlayLayer.class);
        draft = new RichTextDraft(node, fallback);
        options = context.service(LoadOptions.class).orElse(LoadOptions.DEFAULT);
        input = new TextArea() {
            @Override protected void textEdited(TextChange change) {
                if (syncing) return;
                correction = draft.edit(change);
                start = -1;
                refresh();
            }
            @Override public void handle(Event event) {
                super.handle(event);
                correctInput();
            }
            @Override public boolean canUndo() { return draft.canUndo(); }
            @Override public boolean canRedo() { return draft.canRedo(); }
            @Override public boolean undo() { return RichTextEditor.this.history(true); }
            @Override public boolean redo() { return RichTextEditor.this.history(false); }
        };
        syncing = true;
        input.text(draft.value().text());
        input.id("rich.text");
        input.selectionKeptWithoutFocus(true);
        input.themeEnabled(false);
        input.background(EditorStyles.BG_INPUT);
        input.borderColor(EditorStyles.BORDER_INPUT);
        input.fontSize(13);
        input.layout(s -> s.widthPercent(100).height(70).minHeight(28).flexGrow(1).flexShrink(1).padding(6));
        spacing(6);
        layout(s -> s.sizePercent(100, 100).padding(8));
        addChild(line(EditorStyles.sectionLabel("Text"), undo, redo, button("rich.all", "Select all", () -> {
            input.selectAll();
            selection();
        })));
        addChild(input);
        inserts = new RichTextInsert(context, session, view, options, (source, replace) ->
                show(draft.insert(input.selectionStart(), input.selectionEnd(), source, replace)));
        addChild(inserts.row());
        addChild(line(EditorStyles.sectionLabel("Selection"), reset));
        font.id("rich.font");
        font.placeholder("Mixed");
        var names = new LinkedHashSet<String>();
        if (project != null) for (String id : project.resources().ids(PackFonts.FOLDER)) {
            if (PackFonts.supported(id)) names.add(id);
        }
        names.addAll(DefaultFontRegistry.global().faces().keySet());
        for (var run : draft.value().runs()) if (run.style().font() != null) names.add(run.style().font());
        var items = new ArrayList<>(List.of("Inherit font"));
        items.addAll(names);
        font.items(items);
        font.onSelectionChanged(event -> {
            if (syncing || font.selectedIndex() < 0) return;
            String id = font.selectedIndex() == 0 ? null : font.selectedItem();
            format(old -> new Style(id, old.size(), old.color()));
        });
        var swatch = new ColorSwatch("rich.pick", color, "#FFFFFF");
        size.onTextChanged(event -> {
            if (syncing || !input.hasSelection()) return;
            try {
                Float number = size.text().isBlank() ? null : Float.valueOf(size.text().trim());
                invalidSize = number != null && (!Float.isFinite(number) || number < 1);
                if (!invalidSize) format(old -> new Style(old.font(), number, old.color()));
                else refresh();
            } catch (NumberFormatException invalid) {
                invalidSize = true;
                refresh();
            }
        });
        color.onTextChanged(event -> {
            if (syncing || !input.hasSelection()) return;
            try {
                String hex = color.text().isBlank() ? null : ValueEditing.ColorValue.parse(color.text()).format();
                invalidColor = false;
                format(old -> new Style(old.font(), old.size(), hex));
            } catch (IllegalArgumentException invalid) {
                invalidColor = true;
                refresh();
            }
        });
        var fontColumn = column("Font", line(font));
        var sizeColumn = column("Size", line(size));
        var colorColumn = column("Color", line(color, swatch.widget()));
        var tools = line(fontColumn, sizeColumn, colorColumn);
        fontColumn.layout(s -> s.flexGrow(2));
        colorColumn.layout(s -> s.flexGrow(1.7f));
        addChild(tools);
        addChild(EditorStyles.separatorLine());
        addChild(EditorStyles.sectionLabel("Preview"));
        preview.id("rich.preview");
        preview.wrap(true);
        preview.layout(s -> s.widthPercent(100).padding(8).flexShrink(0));
        Widget widget = session.previewWidget(node);
        preview.themeEnabled(false);
        if (widget instanceof WidgetBase base) {
            typography.fontResolver(options.fontResolver());
            typography.resolve(base);
            var colors = base.explainStyle(StyleKeys.TEXT_COLOR, base.activeState());
            if (!colors.isEmpty()) preview.color(StyleKeys.TEXT_COLOR.type().cast(colors.get(0).value()));
            else if (widget instanceof TextWidget label) preview.color(label.color());
            else if (widget instanceof ButtonBase<?> button) preview.color(button.textColor());
        }
        var scroll = new ScrollView(preview);
        EditorStyles.styleScroll(scroll);
        preview.background(EditorStyles.BG_INPUT);
        scroll.layout(s -> s.widthPercent(100).height(68).minHeight(26).flexGrow(1).flexShrink(1));
        addChild(scroll);
        status.id("rich.status");
        addChild(line(status, button("rich.cancel", "Cancel", this::close), apply));
        applyQueuedMutations();

        window = new WindowWidget("Rich text", this).dockable(false).fixedModal(true).resizable(false)
                .closeButtonVisible(false).closeOnOutsideClick(false);
        window.id("rich.window");
        window.background().set(EditorStyles.BG_WINDOW);
        window.on(KeyPressedEvent.TYPE, event -> {
            if (event.keyCode() == KeyCodes.ESCAPE) {
                close();
                event.cancel();
            }
        });
        syncing = false;
        refresh();
    }

    private static VBox column(String label, Widget editor) {
        var column = new VBox();
        column.spacing(3);
        column.addChild(EditorStyles.caption(label));
        column.addChild(editor);
        column.applyQueuedMutations();
        return column;
    }

    private void center() {
        var bounds = overlay.layoutBounds();
        float w = bounds.width() <= 0 ? 470 : Math.min(470, bounds.width() - 8);
        float h = bounds.height() <= 0 ? 380 : Math.min(380, bounds.height() - 8);
        if (width != w || height != h) {
            width = w;
            height = h;
            boolean compact = h < 330;
            spacing(compact ? 3 : 6);
            preview.layout(s -> s.padding(compact ? 3 : 8));
            window.layout(s -> s.size(w, h));
        }
        window.position(Math.max(0, (bounds.width() - w) / 2), Math.max(0, (bounds.height() - h) / 2));
    }

    @Override
    public void tick(FrameContext frame) {
        super.tick(frame);
        if (window.opened()) {
            center();
            correctInput();
            selection();
        }
    }

    private void selection() {
        if (start == input.selectionStart() && end == input.selectionEnd()) return;
        start = input.selectionStart();
        end = input.selectionEnd();
        invalidColor = invalidSize = false;
        var selected = draft.range(start, end);
        boolean active = !selected.isEmpty();
        syncing = true;
        try {
            inserts.selection(draft.selectedSource(start, end));
            Style first = active ? selected.get(0).style() : Style.INHERIT;
            boolean fonts = selected.stream().anyMatch(r -> !Objects.equals(first.font(), r.style().font()));
            boolean sizes = selected.stream().anyMatch(r -> !Objects.equals(first.size(), r.style().size()));
            boolean colors = selected.stream().anyMatch(r -> !Objects.equals(first.color(), r.style().color()));
            font.silentSelectedIndex(fonts ? -1 : first.font() == null ? 0 : font.items().indexOf(first.font()));
            size.placeholder(sizes ? "Mixed" : "Inherit");
            size.text(sizes || first.size() == null ? "" : first.size().toString());
            color.placeholder(colors ? "Mixed" : "Inherit");
            color.text(colors || first.color() == null ? "" : first.color());
            font.enabled(active);
            size.enabled(active);
            color.enabled(active);
            reset.enabled(active);
        } finally {
            syncing = false;
        }
        refresh();
    }

    private void reset() {
        format(old -> Style.INHERIT);
        start = -1;
        selection();
    }

    private void format(UnaryOperator<Style> change) {
        if (syncing || !input.hasSelection()) return;
        try {
            draft.format(input.selectionStart(), input.selectionEnd(), change);
            refresh();
        } catch (IllegalArgumentException bad) {
            error("Use a size ≥ 1 and a hex color.");
        }
    }

    private FontFace resolve(String id) {
        FontFace face = options.fontResolver() == null ? null : options.fontResolver().apply(id);
        if (face == null) face = Fonts.global().find(id);
        if (face == null) throw new IllegalArgumentException("Unknown font '" + id + "'");
        return face;
    }

    private void refresh() {
        undo.enabled(draft.canUndo());
        redo.enabled(draft.canRedo());
        try {
            preview.richText(typography.apply(draft.value().resolve(this::resolve, options.textureResolver(), inserts::sample)));
            if (invalidSize || invalidColor) {
                error(invalidSize ? "Enter a size of at least 1." : "Use #RRGGBB or #RRGGBBAA.");
                return;
            }
            problem = null;
            status.color(EditorStyles.TEXT_LABEL);
            status.text(input.hasSelection() ? "Formatting applies to the selection." : "Select text to format it.");
            apply.enabled(true);
        } catch (IllegalArgumentException bad) {
            error(bad.getMessage());
        }
    }

    private void error(String message) {
        problem = message;
        status.color(EditorStyles.ERROR_RED);
        status.text(message);
        apply.enabled(false);
    }

    private boolean history(boolean back) {
        var state = draft.move(back, input.selectionStart(), input.selectionEnd());
        if (state == null) return false;
        show(state);
        return true;
    }

    private void correctInput() {
        // Модель TextArea завершает перемещение курсора после вызова textEdited.
        if (correction != null) show(correction);
    }

    private void show(RichTextDraft.State state) {
        correction = null;
        syncing = true;
        try {
            input.text(state.value().text());
            input.select(state.start(), state.end());
        } finally {
            syncing = false;
        }
        start = -1;
        selection();
    }

    private void apply() {
        if (problem != null) return;
        if (session.selected().orElse(null) != node) {
            error("Selection changed. Reopen the editor.");
            return;
        }
        if (draft.changed() && !session.apply(draft.commit())) {
            error("Cannot save rich text.");
            return;
        }
        close();
    }

    private void close() {
        window.close();
        overlay.removeOverlay(window);
    }
}
