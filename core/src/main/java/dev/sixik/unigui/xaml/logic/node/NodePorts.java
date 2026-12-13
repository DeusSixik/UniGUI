package dev.sixik.unigui.xaml.logic.node;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Пины ноды при её описании: те, что объявлены полями, и добавленные в {@link BaseNode#ports(NodePorts)}.
 */
public final class NodePorts {
    private final List<NodeType.PinSpec> pins;
    private String entryEvent;
    private boolean pure;

    NodePorts(List<NodeType.PinSpec> pins) {
        this.pins = new ArrayList<>(pins);
    }

    /**
     * Добавляет вход.
     *
     * @param id   имя
     * @param type тип; может содержать переменные типа
     * @return этот же список
     */
    public NodePorts input(String id, String type) {
        return input(id, type, false);
    }

    /**
     * Добавляет вход.
     *
     * @param id       имя
     * @param type     тип
     * @param required {@code true}, если без провода нода не запустится
     * @return этот же список
     */
    public NodePorts input(String id, String type, boolean required) {
        return add(new NodeType.PinSpec(id, true, type, required, null, ""));
    }

    /**
     * Добавляет выход.
     *
     * @param id   имя
     * @param type тип; {@link PinTypes#EXEC} — выход потока
     * @return этот же список
     */
    public NodePorts output(String id, String type) {
        return add(new NodeType.PinSpec(id, false, type, false, null, ""));
    }

    /**
     * Убирает пин, объявленный полем, если в этой настройке он не нужен.
     *
     * @param id имя
     * @return этот же список
     */
    public NodePorts remove(String id) {
        pins.removeIf(pin -> pin.id().equals(id));
        return this;
    }

    /**
     * Меняет тип пина: например, у {@code Param.Get} тип выхода — тип выбранного параметра.
     *
     * @param id   имя пина
     * @param type новый тип; может содержать переменные типа
     * @return этот же список
     */
    public NodePorts type(String id, String type) {
        return change(id, pin -> new NodeType.PinSpec(pin.id(), pin.input(), type, pin.required(), pin.field(), pin.initial()));
    }

    /**
     * @param id       имя входа
     * @param required {@code true}, если без провода нода не запустится
     * @return этот же список
     */
    public NodePorts required(String id, boolean required) {
        return change(id, pin -> new NodeType.PinSpec(pin.id(), pin.input(), pin.type(), required, pin.field(), pin.initial()));
    }

    /**
     * Переносит пин в конец списка: выход {@code then}, объявленный полем, встаёт после входов, добавленных по
     * документу.
     *
     * @param id имя пина
     * @return этот же список
     */
    public NodePorts toEnd(String id) {
        List<NodeType.PinSpec> moved = pins.stream().filter(pin -> pin.id().equals(id)).toList();
        if (moved.isEmpty()) throw new IllegalStateException("No pin '" + id + "'");
        pins.removeAll(moved);
        pins.addAll(moved);
        return this;
    }

    /**
     * @param input {@code true} — входы, {@code false} — выходы
     * @return имена пинов по порядку
     */
    public java.util.List<String> ids(boolean input) {
        return pins.stream().filter(pin -> pin.input() == input).map(NodeType.PinSpec::id).toList();
    }

    /**
     * @param id имя пина
     * @return его тип сейчас; {@code null}, если пина нет
     */
    public String typeOf(String id) {
        return pins.stream().filter(pin -> pin.id().equals(id)).map(NodeType.PinSpec::type).findFirst().orElse(null);
    }

    /**
     * @param id имя пина
     * @return {@code true}, если такой пин есть
     */
    public boolean has(String id) {
        return pins.stream().anyMatch(pin -> pin.id().equals(id));
    }

    /**
     * Делает ноду точкой входа графа: она срабатывает, когда приходит событие с этим именем. Вход {@code exec} у
     * такой ноды обычно убирают.
     *
     * @param event имя события
     * @return этот же список
     */
    public NodePorts entry(String event) {
        this.entryEvent = event;
        return this;
    }

    /**
     * Делает {@link FlowNode} чистой: без входа {@code exec}, она вычисляется, когда нужно её значение (функция без
     * побочных действий). Выходы потока нужно убрать самой.
     *
     * @return этот же список
     */
    public NodePorts pure() {
        this.pure = true;
        pins.removeIf(pin -> pin.input() && pin.id().equals(FlowNode.EXEC));
        return this;
    }

    private NodePorts change(String id, java.util.function.UnaryOperator<NodeType.PinSpec> change) {
        boolean found = false;
        for (int i = 0; i < pins.size(); i++) {
            if (pins.get(i).id().equals(id)) {
                pins.set(i, change.apply(pins.get(i)));
                found = true;
            }
        }
        if (!found) throw new IllegalStateException("No pin '" + id + "'");
        return this;
    }

    String entryEvent() {
        return entryEvent;
    }

    boolean isPure() {
        return pure;
    }

    private NodePorts add(NodeType.PinSpec pin) {
        for (NodeType.PinSpec existing : pins) {
            if (existing.id().equals(pin.id()) && existing.input() == pin.input()) {
                throw new IllegalStateException("Pin '" + pin.id() + "' is declared twice");
            }
        }
        pins.add(pin);
        return this;
    }

    List<NodeType.PinSpec> pins() {
        return Collections.unmodifiableList(pins);
    }
}
