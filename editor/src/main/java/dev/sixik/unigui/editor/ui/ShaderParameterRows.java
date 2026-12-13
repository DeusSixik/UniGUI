package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.edit.Inspector;
import dev.sixik.unigui.xaml.schema.ShaderParameterProperties;
import dev.sixik.unigui.xaml.schema.ValueKind;
import dev.sixik.unigui.xaml.shader.ShaderParameter;
import dev.sixik.unigui.xaml.shader.ShaderTypes;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/**
 * Строки параметров шейдера в группе фона: по строке на параметр графа, как у переменных. Значение пишется
 * атрибутом {@code Shader.<имя>}; пустое поле значит «как в шейдере».
 */
final class ShaderParameterRows {
    private ShaderParameterRows() {
    }

    /**
     * @param node       узел виджета
     * @param shader     имя шейдера фона
     * @param parameters параметры графа; пусто, если шейдер написан на GLSL или не найден
     * @return строки: сначала параметры графа, затем значения, которых в графе уже нет
     */
    static List<Inspector.PropertyView> views(UiNode node, String shader, List<ShaderParameter> parameters) {
        List<Inspector.PropertyView> views = new ArrayList<>();
        Set<String> known = new LinkedHashSet<>();
        for (ShaderParameter parameter : parameters) {
            if (parameter.name().isBlank() || !known.add(parameter.name())) continue;
            String name = ShaderParameterProperties.PREFIX + parameter.name();
            String value = node.attributeText(name).orElse(null);
            String description = parameter.description().isBlank()
                    ? "Shader parameter (" + parameter.type() + ")." : parameter.description();
            String fallback = parameter.type().equals(ShaderTypes.TEXTURE) ? "None" : parameter.defaultValue();
            views.add(new Inspector.PropertyView(name, parameter.name(), BackgroundRows.Type.SHADER.title(),
                    kind(parameter.type()), fallback, description, value, true, problem(parameter.type(), value),
                    List.of()));
        }
        for (UiProperty property : node.properties()) {
            if (property.owner() == null || !property.owner().local().equals(ShaderParameterProperties.OWNER)) continue;
            String member = property.name().local();
            if (known.contains(member)) continue;
            String name = ShaderParameterProperties.PREFIX + member;
            // Шейдер на GLSL параметров не объявляет: о его юниформах редактор ничего не знает.
            String problem = parameters.isEmpty() ? null
                    : "'" + member + "' is not a parameter of shader '" + shader + "'; it has no effect.";
            views.add(new Inspector.PropertyView(name, member, BackgroundRows.Type.SHADER.title(), ValueKind.STRING, "",
                    "Value of the shader uniform '" + member + "'.", node.attributeText(name).orElse(""), true, problem,
                    List.of()));
        }
        return views;
    }

    /**
     * @param type тип параметра
     * @return тип значения контракта, к которому параметр можно привязать; векторы хранятся текстом
     */
    static dev.sixik.unigui.xaml.component.ParamType contractType(String type) {
        return switch (type) {
            case ShaderTypes.FLOAT -> dev.sixik.unigui.xaml.component.ParamType.FLOAT;
            case ShaderTypes.COLOR -> dev.sixik.unigui.xaml.component.ParamType.COLOR;
            case ShaderTypes.TEXTURE -> dev.sixik.unigui.xaml.component.ParamType.TEXTURE;
            default -> dev.sixik.unigui.xaml.component.ParamType.STRING;
        };
    }

    /**
     * @param type тип параметра
     * @return вид поля: число, цвет, картинка или текст для векторов
     */
    static ValueKind kind(String type) {
        return switch (type) {
            case ShaderTypes.FLOAT -> ValueKind.NUMBER;
            case ShaderTypes.COLOR -> ValueKind.COLOR;
            case ShaderTypes.TEXTURE -> ValueKind.RESOURCE_ID;
            default -> ValueKind.STRING;
        };
    }

    /**
     * @param type  тип параметра
     * @param value запись значения или {@code null}
     * @return что не так со значением или {@code null}
     */
    static String problem(String type, String value) {
        return ShaderParameterProperties.problem(type, value);
    }
}
