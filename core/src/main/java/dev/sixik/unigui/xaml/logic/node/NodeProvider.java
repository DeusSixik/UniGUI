package dev.sixik.unigui.xaml.logic.node;

/**
 * Набор нод одного редактора: граф компонента ({@link BlueprintNodes}), в будущем граф шейдера и другие. Нода попадает
 * в набор, если провайдер указан в {@link GraphNode#providers()}. У класса провайдера должен быть конструктор без
 * аргументов: реестр создаёт по одному экземпляру.
 */
public interface NodeProvider {
    /**
     * @return имя набора для сообщений
     */
    default String name() {
        return getClass().getSimpleName();
    }

    /**
     * Проверяет, что нода подходит редактору: например, граф шейдера примет только ноды, которые умеют писать GLSL.
     *
     * @param type тип ноды
     * @return причина отказа или пустая строка
     */
    default String reject(NodeType type) {
        return "";
    }
}
