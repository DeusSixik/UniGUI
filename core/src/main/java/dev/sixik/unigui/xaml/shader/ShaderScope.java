package dev.sixik.unigui.xaml.shader;

import dev.sixik.unigui.xaml.logic.node.NodeScope;

import java.util.List;
import java.util.Optional;

/**
 * Документ шейдера, в котором описывается нода: цель, версия и параметры. Нода получает его через
 * {@link ShaderNode#shader()} в {@link ShaderNode#shape}.
 */
public interface ShaderScope extends NodeScope {
    /**
     * @return цель шейдера
     */
    ShaderTarget target();

    /**
     * @return версия GLSL шейдера
     */
    int version();

    /**
     * @return параметры шейдера
     */
    List<ShaderParameter> parameters();

    /**
     * @param name имя параметра
     * @return параметр
     */
    default Optional<ShaderParameter> parameter(String name) {
        return parameters().stream().filter(parameter -> parameter.name().equals(name)).findFirst();
    }
}
