package dev.sixik.unigui.editor;

import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editorkit.EditorTheme;
import dev.sixik.unigui.widgets.feedback.ContextMenu;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.interaction.Button;

import java.util.List;
import java.util.function.Supplier;

/**
 * Контекстные меню панелей: действия над строкой (очистить, удалить, дублировать) вместо кнопки на каждой строке.
 *
 * <p>Меню открывается правой кнопкой по строке или кнопкой «⋯» и оформляется темой редактора. Слой оверлея и тема
 * берутся из контекста, который их предоставляет {@link DocumentEditor}.</p>
 */
public final class ContextMenus {
    private ContextMenus() {
    }

    /**
     * Строит меню по теме редактора.
     *
     * @param context контекст редактора
     * @param entries пункты
     * @return меню, не добавленное ни в какой слой
     */
    public static ContextMenu build(EditorContext context, List<Entry> entries) {
        return build(context.require(EditorTheme.class), entries, null);
    }

    /**
     * Выбор во вложенном меню закрывает и все внешние: {@code closing} закрывает то, из которого меню открыто.
     */
    private static ContextMenu build(EditorTheme theme, List<Entry> entries, Runnable closing) {
        ContextMenu menu = new ContextMenu();
        theme.styleMenu(menu);
        Runnable close = () -> {
            menu.close();
            if (closing != null) closing.run();
        };
        float width = theme.menuWidth();
        for (Entry entry : entries) {
            if (entry.title() == null) {
                theme.addMenuSeparator(menu, width);
            } else if (!entry.children().isEmpty()) {
                theme.addSubmenu(menu, entry.title(), entry.enabled(), width, build(theme, entry.children(), close));
            } else {
                theme.addMenuItem(menu, entry.title(), entry.shortcut(), entry.enabled(), width, () -> {
                    close.run();
                    if (entry.action() != null) entry.action().run();
                });
            }
        }
        return menu;
    }

    /**
     * Открывает меню в точке.
     *
     * @param context контекст редактора
     * @param x       X в координатах окна
     * @param y       Y в координатах окна
     * @param entries пункты; пустой список ничего не открывает
     */
    public static void open(EditorContext context, float x, float y, List<Entry> entries) {
        if (entries.isEmpty()) return;
        OverlayLayer overlay = context.require(OverlayLayer.class);
        ContextMenu menu = build(context, entries);
        overlay.addOverlay(menu);
        overlay.applyQueuedMutations();
        menu.openAt(x, y);
    }

    /**
     * Открывает меню по правой кнопке на виджете. Пункты вычисляются при каждом открытии.
     *
     * @param target  виджет, по которому щёлкают
     * @param context контекст редактора
     * @param entries источник пунктов
     */
    public static void onSecondaryClick(Widget target, EditorContext context, Supplier<List<Entry>> entries) {
        target.on(PointerPressedEvent.TYPE, event -> {
            if (event.button() != PointerButton.SECONDARY) return;
            open(context, event.rootX(), event.rootY(), entries.get());
            event.cancel();
        });
    }

    /**
     * Кнопка «⋯», открывающая меню под собой.
     *
     * @param context контекст редактора
     * @param entries источник пунктов
     * @return кнопка
     */
    public static Button button(EditorContext context, Supplier<List<Entry>> entries) {
        ToolButton more = new ToolButton(EditorIcons.MORE, "More");
        more.onClick(click -> {
            RectView bounds = more.layoutBounds();
            open(context, bounds.x(), bounds.y() + bounds.height() + 2.0f, entries.get());
        });
        return more;
    }

    /**
     * Пункт меню.
     *
     * @param title    подпись; {@code null} означает разделитель
     * @param enabled  доступен ли пункт
     * @param action   действие
     * @param shortcut клавиши, которые делают то же; только подсказка
     * @param children пункты вложенного меню; пустой список — обычный пункт
     */
    public record Entry(String title, boolean enabled, Runnable action, String shortcut, List<Entry> children) {
        public Entry {
            shortcut = shortcut == null ? "" : shortcut;
            children = children == null ? List.of() : List.copyOf(children);
        }

        private Entry(String title, boolean enabled, Runnable action) {
            this(title, enabled, action, "", List.of());
        }

        /**
         * @param title    подпись
         * @param shortcut клавиши, которые делают то же
         * @param enabled  доступность
         * @param action   действие
         * @return пункт с подсказкой о клавишах
         */
        public static Entry of(String title, String shortcut, boolean enabled, Runnable action) {
            return new Entry(title, enabled, action, shortcut, List.of());
        }

        /**
         * @param title    подпись
         * @param children пункты вложенного меню; без них пункт недоступен
         * @return вложенное меню
         */
        public static Entry submenu(String title, List<Entry> children) {
            return new Entry(title, !children.isEmpty(), null, "", children);
        }

        /**
         * @param title  подпись
         * @param action действие
         * @return доступный пункт
         */
        public static Entry of(String title, Runnable action) {
            return new Entry(title, true, action);
        }

        /**
         * @param title   подпись
         * @param enabled доступность
         * @param action  действие
         * @return пункт
         */
        public static Entry of(String title, boolean enabled, Runnable action) {
            return new Entry(title, enabled, action);
        }

        /**
         * @return разделитель
         */
        public static Entry separator() {
            return new Entry(null, false, null);
        }
    }
}
