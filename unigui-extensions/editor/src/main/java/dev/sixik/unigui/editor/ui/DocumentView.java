package dev.sixik.unigui.editor.ui;

/**
 * Что окно помнит об открытом документе, кроме самого текста: режим, вид предпросмотра и полотна графа, выбранная
 * запись контракта. Панели читают состояние, когда документ становится текущим, и пишут в него при изменениях.
 */
final class DocumentView {
    /**
     * Виды полотна по именам графов; графа, который ещё не показывали, здесь нет.
     */
    final java.util.Map<String, GraphCamera> cameras = new java.util.HashMap<>();
    /**
     * Режим окна или {@code null}, если документ ещё не показывали.
     */
    DocumentModes.Mode mode;
    /**
     * Окно игры для предпросмотра: {@code Free} или {@code ШxВ} в пикселях монитора.
     */
    String screen = "1920x1080";
    /**
     * GUI Scale предпросмотра; {@code 0} — Auto.
     */
    int guiScale;
    /** Temporary override. Zero follows the document's scale provider. */
    float uiScale;
    /** Canvas displacement in editor pixels, measured from the centre of the stage. */
    float panX;
    float panY;
    /**
     * Масштаб предпросмотра; {@code 0} — вписать в панель.
     */
    float zoom;
    /**
     * Показанный граф: имя функции или пустая строка для графа событий.
     */
    String graph = "";
    /**
     * Выбранная запись контракта.
     */
    ComponentView.Entry entry;
    /**
     * Правимая анимация или пустая строка.
     */
    String animation = "";
    /**
     * Показанный момент правимой анимации.
     */
    float animationTime;
    /**
     * Свёрнутые блоки XAML-текста: первые строки с единицы.
     */
    java.util.List<Integer> foldedLines = java.util.List.of();

    /**
     * Сдвиг и масштаб полотна.
     *
     * @param x    сдвиг
     * @param y    сдвиг
     * @param zoom масштаб
     */
    record GraphCamera(float x, float y, float zoom) {
    }
}
