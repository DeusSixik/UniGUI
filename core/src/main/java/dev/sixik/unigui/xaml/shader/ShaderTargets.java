package dev.sixik.unigui.xaml.shader;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Зарегистрированные цели графа шейдера. Встроена {@link UiBackgroundTarget}; мод добавляет свою цель вызовом
 * {@link #register(ShaderTarget)}.
 */
public final class ShaderTargets {
    private static final List<ShaderTarget> TARGETS = new ArrayList<>(List.of(new UiBackgroundTarget()));

    private ShaderTargets() {
    }

    /**
     * @param target цель
     * @throws IllegalArgumentException если цель с таким именем уже есть
     */
    public static synchronized void register(ShaderTarget target) {
        if (find(target.id()).isPresent()) {
            throw new IllegalArgumentException("Shader target '" + target.id() + "' is already registered");
        }
        TARGETS.add(target);
    }

    /**
     * @param id имя цели
     * @return {@code true}, если цель была
     */
    public static synchronized boolean unregister(String id) {
        return TARGETS.removeIf(target -> target.id().equals(id));
    }

    /**
     * @param id имя цели
     * @return цель
     */
    public static synchronized Optional<ShaderTarget> find(String id) {
        return TARGETS.stream().filter(target -> target.id().equals(id)).findFirst();
    }

    /**
     * @return все цели по порядку регистрации
     */
    public static synchronized List<ShaderTarget> all() {
        return List.copyOf(TARGETS);
    }
}
