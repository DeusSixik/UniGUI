package dev.sixik.unigui.editor;

import dev.sixik.unigui.widgets.docking.DockLayoutSnapshot;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * Именованная раскладка панелей («Default», «2 by 3»).
 *
 * <p>Обычную раскладку из четырёх областей собирает {@link #named(String)}. Если нужно дерево другой формы,
 * {@link #custom(String, Supplier)} принимает готовый снимок докинга.</p>
 */
public final class EditorLayout {
    private final String name;
    private final Supplier<DockLayoutSnapshot> snapshot;

    private EditorLayout(String name, Supplier<DockLayoutSnapshot> snapshot) {
        this.name = name;
        this.snapshot = snapshot;
    }

    /**
     * Раскладка из готового снимка докинга.
     *
     * @param name     имя
     * @param snapshot поставщик снимка; вызывается при каждом применении раскладки
     * @return раскладка
     */
    public static EditorLayout custom(String name, Supplier<DockLayoutSnapshot> snapshot) {
        if (name == null || name.isBlank()) throw new IllegalArgumentException("layout name must not be blank");
        return new EditorLayout(name.trim(), Objects.requireNonNull(snapshot, "snapshot"));
    }

    /**
     * Начинает раскладку из областей.
     *
     * @param name имя
     * @return билдер
     */
    public static Builder named(String name) {
        return new Builder(name);
    }

    /** @return имя раскладки */
    public String name() {
        return name;
    }

    /** @return снимок докинга; панели, которых в раскладке нет, остаются закрытыми */
    public DockLayoutSnapshot snapshot() {
        return snapshot.get();
    }

    /** Билдер раскладки из областей. Доли — часть окна, которую занимает область. */
    public static final class Builder {
        private final String name;
        private final dev.sixik.unigui.editorkit.EditorLayout delegate = new dev.sixik.unigui.editorkit.EditorLayout();

        private Builder(String name) {
            if (name == null || name.isBlank()) throw new IllegalArgumentException("layout name must not be blank");
            this.name = name.trim();
        }

        /**
         * @param ids панели центральной области (вкладками)
         * @return этот билдер
         */
        public Builder center(String... ids) {
            delegate.center(ids);
            return this;
        }

        /**
         * @param share доля ширины
         * @param ids   панели левой колонки
         * @return этот билдер
         */
        public Builder left(float share, String... ids) {
            delegate.left(share, ids);
            return this;
        }

        /**
         * Делит левую колонку на две части: панели {@link #left} остаются сверху, эти ложатся под ними.
         *
         * @param upperShare доля высоты верхней части
         * @param ids        панели нижней части левой колонки
         * @return этот билдер
         */
        public Builder leftLower(float upperShare, String... ids) {
            delegate.leftLower(upperShare, ids);
            return this;
        }

        /**
         * @param share доля ширины
         * @param ids   панели правой колонки
         * @return этот билдер
         */
        public Builder right(float share, String... ids) {
            delegate.right(share, ids);
            return this;
        }

        /**
         * @param share доля высоты центральной колонки
         * @param ids   панели нижней области
         * @return этот билдер
         */
        public Builder bottom(float share, String... ids) {
            delegate.bottom(share, ids);
            return this;
        }

        /**
         * @param id панель, которая выбрана при применении раскладки
         * @return этот билдер
         */
        public Builder active(String id) {
            delegate.active(id);
            return this;
        }

        /** @return раскладка */
        public EditorLayout build() {
            DockLayoutSnapshot snapshot = delegate.build();
            return new EditorLayout(name, () -> snapshot);
        }
    }
}
