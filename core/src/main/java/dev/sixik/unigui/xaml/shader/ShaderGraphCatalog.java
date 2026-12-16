package dev.sixik.unigui.xaml.shader;

import dev.sixik.unigui.xaml.logic.node.NodeRegistry;
import dev.sixik.unigui.xaml.logic.node.NodeType;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Палитра редактора графа шейдера. {@code Input.*} предлагается по разу на каждое встроенное значение цели,
 * {@code Parameter.*} — на каждый параметр. Нода, которой нужна версия новее или другая цель, в палитре остаётся,
 * но помечена недоступной с причиной: автор видит, что она есть и что для неё поменять.
 */
public final class ShaderGraphCatalog {
    private ShaderGraphCatalog() {
    }

    /**
     * @param target     цель шейдера
     * @param version    версия GLSL
     * @param parameters параметры документа
     * @param hasOutput  {@code true}, если нода выхода в графе уже есть
     * @return записи в порядке регистрации нод
     */
    public static List<Entry> entries(ShaderTarget target, int version, List<ShaderParameter> parameters,
                                      boolean hasOutput) {
        List<Entry> entries = new ArrayList<>();
        if (!hasOutput) entries.add(new Entry(ShaderGraphCompiler.OUTPUT, "Output", "Output", Map.of(), ""));
        for (NodeType type : NodeRegistry.types(ShaderGraphNodes.class)) {
            if (type.id().equals("Input.*")) {
                for (ShaderTarget.Builtin input : target.inputs()) {
                    entries.add(new Entry("Input." + input.id(), input.title(), type.category(), Map.of(), ""));
                }
                continue;
            }
            if (type.id().equals("Parameter.*")) {
                for (ShaderParameter parameter : parameters) {
                    entries.add(new Entry("Parameter." + parameter.name(), parameter.name(), type.category(), Map.of(), ""));
                }
                continue;
            }
            if (!type.listed() || type.family()) continue;
            entries.add(new Entry(type.id(), type.title(), type.category(), type.initialAttributes(), reason(type, target, version)));
        }
        return entries;
    }

    /**
     * @param type    тип ноды
     * @param target  цель
     * @param version версия GLSL
     * @return почему нода не подходит шейдеру; пусто, если подходит
     */
    public static String reason(NodeType type, ShaderTarget target, int version) {
        ShaderNodeInfo info = type.nodeClass().getAnnotation(ShaderNodeInfo.class);
        if (info == null) return "";
        if (info.version() > version) return "Needs GLSL " + info.version() + "; raise Version in Graph Settings.";
        if (info.targets().length > 0 && !List.of(info.targets()).contains(target.id())) {
            return "Works only in " + String.join(", ", info.targets()) + ".";
        }
        return "";
    }

    /**
     * Пины записей палитры в этом документе. Все ноды ставятся в один пробный граф без проводов, поэтому палитра
     * разбирается один раз; пины, которые зависят от настроек ({@code Input.Time}, {@code Parameter.Tint}),
     * получаются такими, какими их увидит автор.
     *
     * @param root    корень документа графа
     * @param entries записи палитры
     * @return пины по позиции записи; у записи, которую разобрать не удалось, список пуст
     */
    public static List<List<NodeType.Pin>> pins(dev.sixik.unigui.xaml.UiNode root, List<Entry> entries) {
        StringBuilder text = new StringBuilder("<ShaderGraph x:Name=\"Palette\" xmlns:x=\"https://unigui.dev/xaml\"");
        for (String setting : List.of("Target", "Version")) {
            root.attributeText(setting).ifPresent(value -> text.append(' ').append(setting).append("=\"")
                    .append(escape(value)).append('"'));
        }
        text.append("><ShaderGraph.Parameters>");
        for (ShaderParameter parameter : ShaderGraphEdits.parameters(root)) {
            text.append("<Parameter Name=\"").append(escape(parameter.name())).append("\" Type=\"")
                    .append(escape(parameter.type())).append("\"/>");
        }
        text.append("</ShaderGraph.Parameters><ShaderGraph.Graph>");
        for (int i = 0; i < entries.size(); i++) {
            Entry entry = entries.get(i);
            text.append("<Node Id=\"n").append(i).append("\" Type=\"").append(escape(entry.type())).append('"');
            for (Map.Entry<String, String> attribute : entry.attributes().entrySet()) {
                text.append(' ').append(attribute.getKey()).append("=\"").append(escape(attribute.getValue())).append('"');
            }
            text.append("/>");
        }
        text.append("</ShaderGraph.Graph></ShaderGraph>");
        Map<String, List<NodeType.Pin>> found;
        try {
            found = ShaderGraphCompiler.analyze(ShaderGraphDocument.parse("palette", text)).pins();
        } catch (RuntimeException unreadable) {
            found = Map.of();
        }
        List<List<NodeType.Pin>> pins = new ArrayList<>(entries.size());
        for (int i = 0; i < entries.size(); i++) pins.add(found.getOrDefault("n" + i, List.of()));
        return pins;
    }

    /**
     * Вход новой ноды, к которому подойдёт провод из выхода типа {@code type}.
     *
     * @param entry запись палитры
     * @param pins  её пины из {@link #pins}
     * @param type  тип выхода, из которого тянут провод
     * @return идентификатор входа или {@code null}, если подходящего нет
     */
    public static String inputFor(Entry entry, List<NodeType.Pin> pins, String type) {
        List<NodeType.Pin> declared = declared(entry);
        for (NodeType.Pin pin : pins) {
            if (pin.input() && (generic(declared, pin.id(), type) || fits(type, pin.type()))) return pin.id();
        }
        return null;
    }

    /**
     * Выход новой ноды, который можно подать во вход типа {@code type}.
     *
     * @param entry запись палитры
     * @param pins  её пины из {@link #pins}
     * @param type  тип входа, из которого тянут провод
     * @return идентификатор выхода или {@code null}, если подходящего нет
     */
    public static String outputFor(Entry entry, List<NodeType.Pin> pins, String type) {
        List<NodeType.Pin> declared = declared(entry);
        for (NodeType.Pin pin : pins) {
            if (!pin.input() && (generic(declared, pin.id(), type) || fits(pin.type(), type))) return pin.id();
        }
        return null;
    }

    /**
     * Строже {@link ShaderTypes#assignable}: палитра не предлагает растянуть число в вектор и обрезать вектор до
     * числа, иначе на любой провод подходит почти каждая нода. Вручную такой провод протянуть можно.
     */
    private static boolean fits(String from, String to) {
        if (ShaderTypes.glsl(from).equals(ShaderTypes.glsl(to))) return true;
        if (from.equals(ShaderTypes.VEC3) && to.equals(ShaderTypes.COLOR)) return true;
        int source = ShaderTypes.size(from);
        int target = ShaderTypes.size(to);
        return target > 1 && source > target;
    }

    private static List<NodeType.Pin> declared(Entry entry) {
        return NodeRegistry.find(ShaderGraphNodes.class, entry.type()).map(NodeType::declaredPins).orElse(List.of());
    }

    /**
     * Обобщённый пин ({@code T}) принимает любое число или вектор: его тип выводится из провода.
     */
    private static boolean generic(List<NodeType.Pin> declared, String id, String type) {
        if (ShaderTypes.size(type) == 0) return false;
        for (NodeType.Pin pin : declared) if (pin.id().equals(id)) return ShaderTypes.GENERIC.equals(pin.type());
        return false;
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;");
    }

    /**
     * Запись палитры.
     *
     * @param type       тип ноды
     * @param title      подпись
     * @param category   группа
     * @param attributes атрибуты новой ноды
     * @param reason     почему нода сейчас недоступна; пусто, если доступна
     */
    public record Entry(String type, String title, String category, Map<String, String> attributes, String reason) {
        /**
         * @return {@code true}, если ноду можно добавить
         */
        public boolean available() {
            return reason.isEmpty();
        }
    }
}
