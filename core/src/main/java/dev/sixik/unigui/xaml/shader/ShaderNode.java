package dev.sixik.unigui.xaml.shader;

import dev.sixik.unigui.xaml.logic.node.BaseNode;
import dev.sixik.unigui.xaml.logic.node.NodePorts;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Нода графа шейдера: не вычисляет значение, а пишет код GLSL, который его вычислит.
 *
 * <p>Пины — поля типа {@link ShaderValue} с {@code @InputPort}/{@code @OutputPort} и типом из {@link ShaderTypes}.
 * Тип {@code T} выводится по проводам: самый широкий из подключённых векторов, без проводов — {@code float}.
 * Генератор заполняет поля входов и вызывает {@link #emit(ShaderCode)}; нода записывает выходы.</p>
 *
 * <pre>{@code
 * @GraphNode(id = "Math.Add", title = "Add", category = "Math", sign = "+", providers = ShaderGraphNodes.class)
 * public static final class Add extends ShaderNode {
 *     @InputPort(type = "T") public ShaderValue a;
 *     @InputPort(type = "T") public ShaderValue b;
 *     @OutputPort(type = "T") public ShaderValue result;
 *
 *     @Override
 *     protected void emit(ShaderCode code) {
 *         result = code.value(type("result"), "%s + %s", a, b);
 *     }
 * }
 * }</pre>
 *
 * <p>Поля, которые нода заполнила в {@link #shape}, переходят в {@link #emit}: так {@code Input.UV} запоминает,
 * какое встроенное значение отдаёт.</p>
 */
public abstract class ShaderNode extends BaseNode {
    private final Map<String, String> initial = new HashMap<>();
    private final Map<String, String> fromInput = new HashMap<>();
    private Map<String, ShaderValue> inputs = Map.of();
    private Map<String, String> types = Map.of();
    private Map<String, ShaderValue> outputs = new HashMap<>();

    protected ShaderNode() {
    }

    @Override
    protected final void ports(NodePorts ports) {
        shape(ports);
        List<String> generic = new ArrayList<>();
        int size = 0;
        boolean color = true;
        for (String id : ports.ids(true)) {
            if (!ShaderTypes.GENERIC.equals(ports.typeOf(id))) continue;
            generic.add(id);
            String wired = shader().wired(id);
            int wiredSize = wired == null ? 0 : ShaderTypes.size(wired);
            if (wiredSize > size) {
                size = wiredSize;
                color = wired.equals(ShaderTypes.COLOR);
            } else if (wiredSize == size && wiredSize == 4 && !wired.equals(ShaderTypes.COLOR)) {
                color = false;
            }
        }
        String resolved = size == 0 ? ShaderTypes.FLOAT : size == 4 && color ? ShaderTypes.COLOR : ShaderTypes.ofSize(size);
        for (String id : generic) ports.type(id, resolved);
        for (String id : ports.ids(false)) if (ShaderTypes.GENERIC.equals(ports.typeOf(id))) ports.type(id, resolved);
    }

    /**
     * Меняет пины по настройкам и документу: {@code Split} оставляет столько выходов, сколько компонент у входа,
     * {@code Output} берёт пины у цели. Тип {@code T} выводится после этого метода.
     *
     * @param ports пины ноды
     */
    protected void shape(NodePorts ports) {
    }

    /**
     * Пишет код ноды.
     *
     * @param code генерируемый шейдер
     */
    protected abstract void emit(ShaderCode code);

    /**
     * @return документ шейдера; только в {@link #shape}
     */
    protected final ShaderScope shader() {
        return (ShaderScope) scope();
    }

    /**
     * @param pin имя входа, в том числе добавленного в {@link #shape}
     * @return значение уже нужного типа
     */
    protected final ShaderValue in(String pin) {
        ShaderValue value = inputs.get(pin);
        if (value == null) throw new IllegalStateException("No input '" + pin + "'");
        return value;
    }

    /**
     * Записывает выход, добавленный в {@link #shape}; выходы-поля можно просто присвоить.
     *
     * @param pin   имя выхода
     * @param value значение
     */
    protected final void out(String pin, ShaderValue value) {
        outputs.put(pin, value);
    }

    /**
     * @param pin имя пина
     * @return его тип в этом графе ({@code T} уже выведен)
     */
    protected final String type(String pin) {
        String type = types.get(pin);
        if (type == null) throw new IllegalStateException("No pin '" + pin + "'");
        return type;
    }

    /**
     * Задаёт значение входа, добавленного в {@link #shape}, на случай если к нему нет провода и в документе нет
     * значения.
     *
     * @param pin  имя входа
     * @param text значение, как его пишут в атрибуте ({@code 1, 1, 1})
     */
    protected final void initial(String pin, String text) {
        initial.put(pin, text);
    }

    /**
     * Неподключённый вход без значения в документе берёт встроенное значение цели, если оно у цели есть: так
     * {@code Sample Texture} без провода читает {@code UV}, как в Unity.
     *
     * @param pin     имя входа
     * @param builtin встроенное значение цели ({@code UV})
     */
    protected final void fromInput(String pin, String builtin) {
        fromInput.put(pin, builtin);
    }

    void bind(Map<String, ShaderValue> inputs, Map<String, String> types) {
        this.inputs = inputs;
        this.types = types;
        this.outputs = new HashMap<>();
    }

    String initial(String pin) {
        return initial.get(pin);
    }

    String fromInput(String pin) {
        return fromInput.get(pin);
    }

    Map<String, ShaderValue> written() {
        return outputs;
    }
}
