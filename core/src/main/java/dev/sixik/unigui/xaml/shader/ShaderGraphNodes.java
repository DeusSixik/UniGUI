package dev.sixik.unigui.xaml.shader;

import dev.sixik.unigui.xaml.logic.node.NodeProvider;
import dev.sixik.unigui.xaml.logic.node.NodeType;

/**
 * Ноды графа шейдера. Принимает только {@link ShaderNode}: они пишут GLSL, а не исполняются.
 *
 * <pre>{@code
 * @GraphNode(id = "Math.Add", title = "Add", category = "Math", providers = ShaderGraphNodes.class)
 * }</pre>
 */
public final class ShaderGraphNodes implements NodeProvider {
    @Override
    public String name() {
        return "Shader Graph";
    }

    @Override
    public String reject(NodeType type) {
        return ShaderNode.class.isAssignableFrom(type.nodeClass()) ? "" : "a shader node must extend ShaderNode";
    }
}
