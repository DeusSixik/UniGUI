package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.widgets.graph.node.ValueEditor;
import dev.sixik.unigui.xaml.edit.GameAssets;

import java.util.ArrayList;
import java.util.List;

/**
 * Значение пина графа, которое хранит имя картинки или шейдера.
 */
final class AssetValue implements ValueEditor {
    private static final float HEIGHT = 18.0f;
    private static final float WIDTH = 104.0f;
    private final AssetField field;
    private final List<Runnable> listeners = new ArrayList<>();

    AssetValue(EditorContext context, GameAssets.Kind kind, String value) {
        field = new AssetField(context, null, kind, value, "None", next -> listeners.forEach(Runnable::run));
        // На ноде нет строки, которую поле растягивало бы: ширину задаёт место пина.
        field.layout(style -> style.width(WIDTH).height(HEIGHT).flexGrow(0.0f).flexShrink(0.0f));
    }

    private static String text(Object value) {
        return value == null ? "" : value.toString();
    }

    @Override
    public Widget widget() {
        return field;
    }

    @Override
    public Object value() {
        return field.value();
    }

    @Override
    public void value(Object value) {
        if (field.value().equals(text(value))) return;
        silentValue(value);
        listeners.forEach(Runnable::run);
    }

    @Override
    public void silentValue(Object value) {
        field.value(text(value));
    }

    @Override
    public String serialize() {
        return field.value();
    }

    @Override
    public void deserialize(String text) {
        silentValue(text);
    }

    @Override
    public void onChange(Runnable listener) {
        listeners.add(listener);
    }

    @Override
    public float preferredWidth() {
        return WIDTH;
    }
}
