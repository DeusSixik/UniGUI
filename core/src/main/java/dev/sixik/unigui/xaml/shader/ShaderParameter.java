package dev.sixik.unigui.xaml.shader;

/**
 * Параметр графа шейдера: юниформа, значение которой задаёт виджет.
 *
 * @param name         имя; оно же имя юниформы
 * @param type         тип ({@link ShaderTypes})
 * @param defaultValue значение по умолчанию как в документе или пустая строка
 * @param description  подсказка или пустая строка
 */
public record ShaderParameter(String name, String type, String defaultValue, String description) {
}
