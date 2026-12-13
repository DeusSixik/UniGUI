package dev.sixik.unigui.xaml.logic.node;

import dev.sixik.unigui.xaml.logic.node.builtin.BuiltinNodes;

import java.util.*;

/**
 * Зарегистрированные типы нод. Мод добавляет свои ноды одним вызовом при запуске:
 *
 * <pre>{@code
 * NodeRegistry.register(MachineInfoNode.class, SpawnParticleNode.class);
 * }</pre>
 *
 * <p>Порядок регистрации — порядок в палитре. Встроенные ноды ({@link BuiltinNodes}) регистрируются первыми.</p>
 */
public final class NodeRegistry {
    /**
     * Типы по порядку регистрации; имя уникально в пределах провайдера: {@code Math.Add} есть и у графа компонента, и у шейдера.
     */
    private static final List<NodeType> TYPES = new ArrayList<>();
    private static final Map<Class<? extends NodeProvider>, NodeProvider> PROVIDERS = new LinkedHashMap<>();
    private static long version;

    static {
        BuiltinNodes.register();
        dev.sixik.unigui.xaml.shader.nodes.ShaderNodes.register();
    }

    private NodeRegistry() {
    }

    /**
     * Регистрирует типы нод.
     *
     * @param types классы с {@link GraphNode}
     * @throws IllegalArgumentException если класс описан неверно, тип с таким именем уже есть или провайдер его не
     *                                  принимает; ни один тип из вызова тогда не регистрируется
     */
    @SafeVarargs
    public static synchronized void register(Class<? extends BaseNode>... types) {
        List<NodeType> read = new ArrayList<>();
        for (Class<? extends BaseNode> type : types) {
            NodeType node = NodeType.of(type);
            NodeType existing = TYPES.stream().filter(other -> clash(other, node)).findFirst().orElse(null);
            if (existing != null || read.stream().anyMatch(other -> clash(other, node))) {
                throw new IllegalArgumentException("Node type '" + node.id() + "' is already registered"
                        + (existing == null ? "" : " by " + existing.nodeClass().getName()));
            }
            for (Class<? extends NodeProvider> providerClass : node.providers()) {
                String reason = provider(providerClass).reject(node);
                if (!reason.isEmpty()) {
                    throw new IllegalArgumentException("Node type '" + node.id() + "' does not fit "
                            + provider(providerClass).name() + ": " + reason);
                }
            }
            read.add(node);
        }
        TYPES.addAll(read);
        version++;
    }

    private static boolean clash(NodeType a, NodeType b) {
        return a.id().equals(b.id()) && a.providers().stream().anyMatch(b.providers()::contains);
    }

    /**
     * Убирает тип ноды: мод, который перезагружает свои ноды, или тест.
     *
     * @param id тип ноды
     * @return {@code true}, если он был
     */
    public static synchronized boolean unregister(String id) {
        boolean removed = TYPES.removeIf(type -> type.id().equals(id));
        if (removed) version++;
        return removed;
    }

    /**
     * @param id тип ноды
     * @return первый зарегистрированный тип с таким именем в любом провайдере; пусто, если его нет
     */
    public static synchronized Optional<NodeType> find(String id) {
        return lookup(TYPES, id);
    }

    private static Optional<NodeType> lookup(List<NodeType> types, String id) {
        for (NodeType type : types) if (type.id().equals(id)) return Optional.of(type);
        int dot = id.indexOf('.');
        if (dot <= 0 || dot == id.length() - 1) return Optional.empty();
        String family = id.substring(0, dot) + ".*";
        for (NodeType type : types) if (type.id().equals(family)) return Optional.of(type);
        return Optional.empty();
    }

    /**
     * @param provider набор нод
     * @param id       тип ноды
     * @return тип, если он есть в этом наборе
     */
    public static synchronized Optional<NodeType> find(Class<? extends NodeProvider> provider, String id) {
        return lookup(types(provider), id);
    }

    /**
     * @param provider набор нод
     * @return его типы в порядке регистрации
     */
    public static synchronized List<NodeType> types(Class<? extends NodeProvider> provider) {
        return TYPES.stream().filter(type -> type.providers().contains(provider)).toList();
    }

    /**
     * @return все типы в порядке регистрации
     */
    public static synchronized List<NodeType> all() {
        return List.copyOf(TYPES);
    }

    /**
     * @param type класс провайдера
     * @return его единственный экземпляр
     */
    public static synchronized NodeProvider provider(Class<? extends NodeProvider> type) {
        return PROVIDERS.computeIfAbsent(type, ignored -> {
            try {
                var constructor = type.getDeclaredConstructor();
                constructor.setAccessible(true);
                return constructor.newInstance();
            } catch (ReflectiveOperationException failure) {
                throw new IllegalArgumentException(type.getName() + " needs a constructor without arguments", failure);
            }
        });
    }

    /**
     * @return число, меняющееся при каждой регистрации: скомпилированные графы по нему устаревают
     */
    public static synchronized long version() {
        return version;
    }
}
