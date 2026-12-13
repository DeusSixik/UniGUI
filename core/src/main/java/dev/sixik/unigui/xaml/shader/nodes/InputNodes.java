package dev.sixik.unigui.xaml.shader.nodes;

import dev.sixik.unigui.xaml.logic.node.GraphNode;
import dev.sixik.unigui.xaml.logic.node.NodeAttribute;
import dev.sixik.unigui.xaml.logic.node.NodePorts;
import dev.sixik.unigui.xaml.logic.node.OutputPort;
import dev.sixik.unigui.xaml.shader.*;

import java.util.ArrayList;
import java.util.List;

/**
 * Ноды, которые берут значения извне графа: выход шейдера, встроенные значения цели, параметры и константы.
 */
public final class InputNodes {
    private InputNodes() {
    }

    /**
     * Выход шейдера: пины задаёт цель ({@code Color} у фона виджета).
     */
    @GraphNode(id = ShaderGraphCompiler.OUTPUT, title = "Output", category = "Output", palette = false,
            providers = ShaderGraphNodes.class)
    public static final class Output extends ShaderNode {
        private List<String> outputs = List.of();

        @Override
        protected void shape(NodePorts ports) {
            List<String> ids = new ArrayList<>();
            for (ShaderTarget.Output output : shader().target().outputs()) {
                ports.input(output.id(), output.type());
                initial(output.id(), output.initial());
                ids.add(output.id());
            }
            outputs = ids;
        }

        @Override
        protected void emit(ShaderCode code) {
            for (String output : outputs) code.result(output, in(output));
        }
    }

    /**
     * Встроенное значение цели: {@code Input.UV}, {@code Input.Time}.
     */
    @GraphNode(id = "Input.*", title = "Input", category = "Input", providers = ShaderGraphNodes.class)
    public static final class Input extends ShaderNode {
        private String builtin;

        @Override
        protected void shape(NodePorts ports) {
            ShaderScope scope = shader();
            ShaderTarget.Builtin found = scope.target().input(scope.suffix()).orElseThrow(() -> scope.fail("Node '"
                    + scope.nodeId() + "': target " + scope.target().id() + " has no input '" + scope.suffix()
                    + "'. Inputs: " + scope.target().inputs().stream().map(ShaderTarget.Builtin::id).toList() + "."));
            builtin = found.id();
            ports.output("value", found.type());
        }

        @Override
        protected void emit(ShaderCode code) {
            out("value", code.builtin(builtin));
        }
    }

    /**
     * Параметр шейдера: {@code Parameter.Tint}. Значение задаёт виджет юниформой с тем же именем.
     */
    @GraphNode(id = "Parameter.*", title = "Parameter", category = "Parameters", providers = ShaderGraphNodes.class)
    public static final class Parameter extends ShaderNode {
        private String name;
        private String type;

        @Override
        protected void shape(NodePorts ports) {
            ShaderScope scope = shader();
            ShaderParameter found = scope.parameter(scope.suffix()).orElseThrow(() -> scope.fail("Node '"
                    + scope.nodeId() + "' refers to parameter '" + scope.suffix() + "' which the shader does not "
                    + "declare. Declared: " + scope.parameters().stream().map(ShaderParameter::name).toList() + "."));
            name = found.name();
            type = found.type();
            ports.output("value", type);
        }

        @Override
        protected void emit(ShaderCode code) {
            out("value", code.uniform(name, type));
        }
    }

    /**
     * Постоянное значение: атрибут {@code Value}.
     */
    public abstract static class Constant extends ShaderNode {
        @NodeAttribute(id = "Value")
        public String text;
        @OutputPort(type = "T")
        public ShaderValue value;
        private String literal;

        protected abstract String kind();

        @Override
        protected void shape(NodePorts ports) {
            ports.type("value", kind());
            literal = text == null || text.isBlank() ? ShaderTypes.zero(kind()) : ShaderTypes.literal(kind(), text);
        }

        @Override
        protected void emit(ShaderCode code) {
            value = code.inline(kind(), literal);
        }
    }

    @GraphNode(id = "Constant.Float", title = "Float", category = "Input", providers = ShaderGraphNodes.class)
    public static final class FloatConstant extends Constant {
        @Override
        protected String kind() {
            return ShaderTypes.FLOAT;
        }
    }

    @GraphNode(id = "Constant.Vector2", title = "Vector 2", category = "Input", providers = ShaderGraphNodes.class)
    public static final class Vector2Constant extends Constant {
        @Override
        protected String kind() {
            return ShaderTypes.VEC2;
        }
    }

    @GraphNode(id = "Constant.Vector3", title = "Vector 3", category = "Input", providers = ShaderGraphNodes.class)
    public static final class Vector3Constant extends Constant {
        @Override
        protected String kind() {
            return ShaderTypes.VEC3;
        }
    }

    @GraphNode(id = "Constant.Vector4", title = "Vector 4", category = "Input", providers = ShaderGraphNodes.class)
    public static final class Vector4Constant extends Constant {
        @Override
        protected String kind() {
            return ShaderTypes.VEC4;
        }
    }

    @GraphNode(id = "Constant.Color", title = "Color", category = "Input", providers = ShaderGraphNodes.class)
    public static final class ColorConstant extends Constant {
        @Override
        protected String kind() {
            return ShaderTypes.COLOR;
        }
    }
}
