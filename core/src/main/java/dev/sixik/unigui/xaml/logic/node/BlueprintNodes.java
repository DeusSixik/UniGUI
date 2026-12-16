package dev.sixik.unigui.xaml.logic.node;

/**
 * Ноды графа компонента (редактор UI, вкладка Graph). Принимает {@link PureNode} и {@link FlowNode}: их исполняет
 * {@link dev.sixik.unigui.xaml.logic.GraphRuntime}.
 */
public final class BlueprintNodes implements NodeProvider {
    @Override
    public String name() {
        return "Blueprint";
    }

    @Override
    public String reject(NodeType type) {
        return type.runnable() ? "" : "a graph node must extend PureNode or FlowNode";
    }
}
