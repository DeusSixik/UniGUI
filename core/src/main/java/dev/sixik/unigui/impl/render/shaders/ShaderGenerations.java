package dev.sixik.unigui.impl.render.shaders;

import java.util.HashMap;
import java.util.Map;

/**
 * Помнит, какой исходник сейчас у каждого шейдера. Бэкенды ключуют программы по содержимому
 * ({@code ShaderSource.intId()}), поэтому правка шейдера в редакторе даёт новую программу; этот учёт говорит, какую
 * старую программу того же шейдера пора освободить, чтобы при долгой правке они не копились.
 *
 * <p>Не потокобезопасен: им пользуется поток рендера.</p>
 */
public final class ShaderGenerations {
    /**
     * Ключ, которого нет: {@code ShaderSource.intId()} никогда не равен нулю.
     */
    public static final int NONE = 0;

    private final Map<String, Integer> current = new HashMap<>();

    /**
     * Отмечает, что шейдер {@code id} теперь рисуется исходником с ключом {@code key}.
     *
     * @param id  имя шейдера
     * @param key ключ исходника
     * @return ключ прежнего исходника этого шейдера, который больше не нужен, или {@link #NONE}
     */
    public int use(String id, int key) {
        Integer previous = current.put(id, key);
        if (previous == null || previous == key) return NONE;
        // Тот же исходник мог прийти и под другим именем: тогда его программа ещё нужна.
        return current.containsValue(previous) ? NONE : previous;
    }

    /**
     * Забывает все шейдеры, например вместе с программами при перезагрузке ресурсов.
     */
    public void clear() {
        current.clear();
    }
}
