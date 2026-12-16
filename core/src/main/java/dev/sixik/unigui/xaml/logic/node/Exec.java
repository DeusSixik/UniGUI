package dev.sixik.unigui.xaml.logic.node;

/**
 * Выход потока выполнения {@link FlowNode}. Поле с {@link OutputPort} получает его перед {@link FlowNode#run()}.
 */
public final class Exec {
    private final String id;
    private final BaseNode owner;

    Exec(String id, BaseNode owner) {
        this.id = id;
        this.owner = owner;
    }

    /**
     * @return имя пина
     */
    public String id() {
        return id;
    }

    /**
     * Продолжает выполнение по этому выходу, когда нода закончит работу. Выходы данных отправляются сразу.
     */
    public void fire() {
        owner.flush();
        owner.context().continueWith(id);
    }

    /**
     * Выполняет цепочку этого выхода и возвращается в ноду: {@link FlowNode#resumed()} отдаст {@code state}. Так
     * устроены циклы.
     *
     * @param state что нода хочет помнить до возврата
     */
    public void runThenReturn(Object state) {
        owner.flush();
        owner.context().runThenReturn(id, state);
    }

    @Override
    public String toString() {
        return id;
    }
}
