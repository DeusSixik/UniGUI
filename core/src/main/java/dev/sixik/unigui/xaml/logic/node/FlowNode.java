package dev.sixik.unigui.xaml.logic.node;

/**
 * Нода с потоком выполнения: у неё есть вход {@code exec}, а выходы потока — поля {@link Exec}. Как
 * {@code Flow.Branch} или {@code Debug.Print}.
 */
public abstract class FlowNode extends BaseNode {
    /**
     * Вход потока, который есть у каждой такой ноды.
     */
    public static final String EXEC = "exec";

    protected FlowNode() {
    }

    /**
     * Делает работу ноды и переходит дальше через {@link Exec#fire()}.
     */
    protected abstract void run();

    /**
     * @return состояние, переданное в {@link Exec#runThenReturn(Object)}, когда выполнение вернулось в ноду; иначе
     * {@code null}
     */
    protected final Object resumed() {
        return context().returned();
    }
}
