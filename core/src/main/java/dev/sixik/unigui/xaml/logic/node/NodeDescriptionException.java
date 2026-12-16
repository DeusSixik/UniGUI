package dev.sixik.unigui.xaml.logic.node;

/**
 * Ошибка в описании ноды с готовым текстом, который компилятор показывает как есть. Обычное
 * {@link IllegalArgumentException} он дополняет началом {@code Node 'id': }.
 */
public final class NodeDescriptionException extends IllegalArgumentException {
    public NodeDescriptionException(String message) {
        super(message);
    }
}
