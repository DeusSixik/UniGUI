package dev.sixik.unigui.xaml.logic.node;

/**
 * Нода без потока выполнения: вычисляет выходы из входов, когда кому-то нужно её значение. Как {@code Math.Add} или
 * {@code List.Length}.
 */
public abstract class PureNode extends BaseNode {
    protected PureNode() {
    }

    /**
     * Заполняет поля выходов по полям входов.
     */
    protected abstract void compute();
}
