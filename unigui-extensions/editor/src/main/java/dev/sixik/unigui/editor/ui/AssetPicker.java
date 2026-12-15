package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.data.VirtualListView;
import dev.sixik.unigui.widgets.feedback.OverlayDismissable;
import dev.sixik.unigui.widgets.feedback.OverlayHostAware;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.xaml.edit.GameAssets;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

/**
 * Список ассетов с картинками и поиском, который открывается под полем: сначала ассеты проекта, затем игры. Имя, которого
 * в списке нет, можно набрать в поиске и поставить как есть.
 */
final class AssetPicker extends Box implements OverlayHostAware, OverlayDismissable {
    private static final float WIDTH = 280.0f;
    private static final float ROW = 20.0f;
    private static final float PAD = 4.0f;
    private static final int ROWS = 12;
    private final Assets assets;
    private final GameAssets.Kind kind;
    private final String current;
    private final Consumer<String> chosen;
    private final TextField search = EditorStyles.searchField();
    private final VirtualListView list = new VirtualListView();
    private final List<Assets.Ref> all = new ArrayList<>();
    private List<Row> rows = List.of();
    private OverlayLayer layer;
    private float left;
    private float top;
    private boolean focusPending = true;
    /**
     * @param assets  источник ассетов
     * @param kind    какой ассет нужен полю
     * @param current поставленное имя или пустая строка
     * @param chosen  получает выбранное имя; пустая строка сбрасывает значение
     */
    AssetPicker(Assets assets, GameAssets.Kind kind, String current, Consumer<String> chosen) {
        this.assets = assets;
        this.kind = kind;
        this.current = current;
        this.chosen = chosen;
        all.addAll(assets.ofProject(kind));
        all.addAll(Assets.ofGame(kind));
        id("asset.picker");
        themeEnabled(false);
        background(EditorStyles.BG_DROPDOWN_HOST);
        border(EditorStyles.BORDER_DROPDOWN_HOST);
        radius(EditorStyles.RADIUS);
        search.id("asset.search");
        search.placeholder("Search or type an id");
        search.onTextChanged(event -> refresh());
        list.itemHeight(ROW);
        list.renderer(ContentTile.NO_SELECTION);
        list.verticalScrollBar().trackColor().set(EditorStyles.SCROLLBAR_TRACK);
        list.verticalScrollBar().thumbColor().set(EditorStyles.SCROLLBAR_THUMB);
        addChild(search);
        addChild(list);
        applyQueuedMutations();
        refresh();
    }

    /**
     * Папка {@code textures/} есть у каждой картинки игры: без неё видно начало имени, а не одинаковые слова.
     */
    private static String shown(String id) {
        return id.replace(":textures/", ":").replace(":shaders/", ":");
    }

    /**
     * @return имена в списке по порядку; нужны тестам
     */
    List<String> values() {
        return rows.stream().map(Row::value).toList();
    }

    /**
     * @return строка списка с обработчиком выбора; нужна тестам
     */
    Widget row(int index) {
        return row(rows.get(index));
    }

    /**
     * Отбирает строки по поиску, как это делает ввод в поле.
     */
    void search(String text) {
        search.text(text);
        refresh();
    }

    private void refresh() {
        String text = search.text().trim();
        String query = text.toLowerCase(Locale.ROOT);
        List<Row> next = new ArrayList<>();
        if (query.isEmpty() && !current.isEmpty()) next.add(new Row("None", "", null));
        for (Assets.Ref ref : all) {
            if (query.isEmpty() || ref.id().toLowerCase(Locale.ROOT).contains(query)) {
                next.add(new Row(shown(ref.id()), ref.id(), ref));
            }
        }
        if (!text.isEmpty() && all.stream().noneMatch(ref -> ref.id().equals(text))) {
            next.add(new Row("Use \"" + text + "\"", text, null));
        }
        rows = List.copyOf(next);
        list.itemFactory(index -> row(rows.get(index)));
        list.itemCount(rows.size());
        list.scrollTo(0.0f);
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private Widget row(Row row) {
        Widget picture = row.ref() == null ? Picture.icon(row.value().isEmpty() ? EditorIcons.CLOSE : Assets.icon(kind),
                EditorStyles.TEXT_MUTED, 0.8f) : assets.preview(row.ref(), ContentTile.LIST_ICON);
        ContentTile tile = new ContentTile(row.title(), picture, null, true, () -> row.value().equals(current));
        tile.id("asset.pick." + row.value());
        tile.onClick(click -> pick(row));
        return tile;
    }

    private void pick(Row row) {
        dismiss();
        chosen.accept(row.value());
    }

    /**
     * @param overlay слой окна
     * @param x       X под полем
     * @param y       Y под полем
     */
    void openAt(OverlayLayer overlay, float x, float y) {
        layer = overlay;
        left = x;
        top = y;
        overlay.addOverlay(this);
        overlay.applyQueuedMutations();
    }

    // ------------------------------------------------------------------ всплывающее окно

    @Override
    public void handle(Event event) {
        super.handle(event);
        if (event.isCancelled() || !(event instanceof KeyPressedEvent key) || key.phase() == EventPhase.CAPTURE) return;
        if (key.keyCode() == KeyCodes.ESCAPE) {
            dismiss();
            event.cancel();
        } else if ((key.keyCode() == KeyCodes.ENTER || key.keyCode() == KeyCodes.KEYPAD_ENTER) && !rows.isEmpty()
                && !search.text().isBlank()) {
            pick(rows.get(0));
            event.cancel();
        }
    }

    @Override
    public void measure(LayoutContext context) {
        if (focusPending && uiContext() != null) {
            focusPending = false;
            uiContext().focusManager().requestFocus(search); // искать можно сразу
        }
        search.measure(context);
        list.measure(context);
        setDesiredSize(WIDTH, PAD * 3.0f + ROW + ROW * Math.max(3, Math.min(ROWS, rows.size())));
    }

    @Override
    public void arrange(RectView bounds) {
        arrangeInHost(bounds);
    }

    @Override
    public void arrangeInHost(RectView host) {
        float w = desiredSize().width();
        float h = desiredSize().height();
        float x = Math.max(host.x(), Math.min(left, host.x() + host.width() - w));
        float y = Math.max(host.y(), Math.min(top, host.y() + host.height() - h));
        mutableLayoutBounds().set(x, y, w, h);
        search.arrange(new MutableRect(x + PAD, y + PAD, w - PAD * 2.0f, ROW));
        list.arrange(new MutableRect(x + PAD, y + PAD * 2.0f + ROW, w - PAD * 2.0f, h - PAD * 3.0f - ROW));
    }

    @Override
    public boolean isOpenOverlay() {
        return layer != null;
    }

    @Override
    public boolean dismissOnOutsideClick() {
        return true;
    }

    @Override
    public boolean isInteractionTarget(Widget target) {
        for (Widget at = target; at != null; at = at.parent()) if (at == this) return true;
        return false;
    }

    @Override
    public void dismiss() {
        if (layer == null) return;
        OverlayLayer host = layer;
        layer = null;
        host.removeOverlay(this);
    }

    /**
     * Строка списка: ассет, а без него — сброс значения или набранное имя.
     */
    private record Row(String title, String value, Assets.Ref ref) {
    }
}
