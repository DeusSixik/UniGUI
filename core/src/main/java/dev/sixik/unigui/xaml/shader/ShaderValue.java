package dev.sixik.unigui.xaml.shader;

/**
 * Значение в генерируемом шейдере: выражение GLSL и его тип. Его получают поля входов {@link ShaderNode}, им же
 * заполняют поля выходов.
 *
 * @param code выражение GLSL: имя переменной, встроенное значение или константа
 * @param type тип пина ({@link ShaderTypes})
 */
public record ShaderValue(String code, String type) {
    /**
     * @return выражение, безопасное рядом с оператором
     */
    public String operand() {
        return ShaderTypes.operand(code);
    }

    @Override
    public String toString() {
        return code;
    }
}
