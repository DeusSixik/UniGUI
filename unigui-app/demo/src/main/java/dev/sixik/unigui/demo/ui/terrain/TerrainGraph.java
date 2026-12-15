package dev.sixik.unigui.demo.ui.terrain;

import dev.sixik.unigui.widgets.graph.NodeGraph;
import dev.sixik.unigui.widgets.graph.NodeGraphConnection;
import dev.sixik.unigui.widgets.graph.NodeGraphConnectionPolicy;
import dev.sixik.unigui.widgets.graph.NodeGraphConnectionValidation;
import dev.sixik.unigui.widgets.graph.NodeGraphItem;
import dev.sixik.unigui.widgets.graph.node.NodeBuilder;
import dev.sixik.unigui.widgets.graph.node.NodeType;
import dev.sixik.unigui.widgets.graph.node.PortType;
import dev.sixik.unigui.widgets.graph.node.RerouteModule;
import dev.sixik.unigui.widgets.graph.node.ValueEditors;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Builds the demo graph and reads the live dependency chain feeding its terrain output. */
final class TerrainGraph {
    /** Registry ID for seeded noise sources. */
    static final String NOISE = "noise";
    /** Registry ID for height multipliers. */
    static final String SCALE = "height-scale";
    /** Stable ID of the node consumed by the preview. */
    static final String OUTPUT = "terrain-output";
    /** Wire type for a height function of scene X and Z. */
    private static final String HEIGHT = "height-field";
    /** Input port type for local numeric parameters. */
    private static final String PARAMETER = "terrain-parameter";
    /** Single incoming wire port on modifiers and the output. */
    private static final String INPUT = "in";
    /** Outgoing height port on generators and modifiers. */
    private static final String RESULT = "out";

    private TerrainGraph() {}

    /**
     * Creates a graph with a connected Noise, Height Scale and Output chain.
     *
     * @return a new graph with a palette and native graph editing enabled
     */
    static NodeGraph create() {
        NodeGraph graph = new NodeGraph().nodePaletteEnabled(true).minimapEnabled(true);
        graph.portTypes().register(PortType.data(HEIGHT, 0xFF67C3A5))
                .register(PortType.data(PARAMETER, 0xFF9DAAAB));
        graph.nodeTypes().register(NodeType.of(NOISE, "Noise", "Terrain", id -> NodeBuilder.node(id)
                .header("Noise").color(0xFF245A65)
                .output(RESULT, "Height", HEIGHT)
                .input("seed", "Seed", PARAMETER, ValueEditors.integer(12345, -1000000, 1000000))
                .input("frequency", "Frequency", PARAMETER, ValueEditors.number(0.085, 0.025, 0.3))
                .input("amplitude", "Amplitude", PARAMETER, ValueEditors.number(8, 0, 12))
                .build()));
        graph.nodeTypes().register(NodeType.of(SCALE, "Height Scale", "Terrain", id -> NodeBuilder.node(id)
                .header("Height Scale").color(0xFF51466C)
                .row(INPUT, "Height", HEIGHT, RESULT, "Scaled", HEIGHT)
                .input("multiplier", "Multiplier", PARAMETER, ValueEditors.number(1.25, 0, 3))
                .build()));
        graph.connectionPolicy((model, from, to) -> {
            NodeGraphConnectionValidation standard = NodeGraphConnectionPolicy.DEFAULT.validate(model, from, to);
            if (!standard.valid()) return standard;
            if (PARAMETER.equals(model.port(to).type())) {
                return NodeGraphConnectionValidation.invalid("Edit this parameter in the node or Inspector");
            }
            String item = from.itemId();
            Set<String> visited = new HashSet<>();
            while (item != null && visited.add(item)) {
                if (item.equals(to.itemId())) return NodeGraphConnectionValidation.invalid("Terrain graph cannot contain cycles");
                item = source(model, item);
            }
            return standard;
        });
        graph.spawn(NOISE, NOISE, 24, 40);
        NodeGraphItem scale = graph.spawn(SCALE, SCALE, 234, 40);
        graph.addItem(output());
        graph.addConnection("noise-to-scale", NOISE, RESULT, SCALE, INPUT);
        graph.addConnection("scale-to-output", SCALE, RESULT, OUTPUT, INPUT);
        graph.selectItem(scale);
        return graph;
    }

    /**
     * Creates the single preview output at its default graph position.
     *
     * @return output node with one height input
     */
    static NodeGraphItem output() {
        return NodeBuilder.node(OUTPUT).at(444, 40).header("Terrain Output").color(0xFF355C46)
                .requiredInput(INPUT, "Height", HEIGHT).build();
    }

    /**
     * Reads the current output chain once before the mesh samples it. Reroutes forward the
     * incoming height unchanged. A missing source is represented by the flat field.
     *
     * @param graph demo graph containing the output and its inputs
     * @return immutable field settings, or the flat field if no noise source reaches the output
     */
    static TerrainMesh.HeightField read(NodeGraph graph) {
        List<Double> multipliers = new ArrayList<>();
        Set<String> visited = new HashSet<>();
        String id = source(graph, OUTPUT);
        while (id != null && visited.add(id)) {
            NodeGraphItem item = graph.item(id);
            if (item == null) break;
            switch (item.typeId()) {
                case NOISE -> {
                    return new TerrainMesh.HeightField(((Number) item.value("seed")).intValue(),
                            number(item, "frequency"), number(item, "amplitude"), List.copyOf(multipliers));
                }
                case SCALE -> multipliers.add(number(item, "multiplier"));
                case RerouteModule.DATA_TYPE_ID -> { }
                default -> { return TerrainMesh.HeightField.FLAT; }
            }
            id = source(graph, id);
        }
        return TerrainMesh.HeightField.FLAT;
    }

    /**
     * Finds the enabled source of a node's single height input.
     *
     * @param graph graph owning the connections
     * @param itemId sink node ID
     * @return source node ID, or null for a disconnected input
     */
    private static String source(NodeGraph graph, String itemId) {
        for (NodeGraphConnection wire : graph.connections()) {
            if (wire.enabled() && wire.toItemId().equals(itemId) && wire.toPortId().equals(INPUT)) {
                return wire.fromItemId();
            }
        }
        return null;
    }

    /**
     * Reads a numeric port parameter with its configured bounds already applied.
     *
     * @param item node owning the editor
     * @param port identifier of the numeric parameter
     * @return value as a double
     */
    static double number(NodeGraphItem item, String port) {
        return ((Number) item.value(port)).doubleValue();
    }
}
