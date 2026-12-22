package dev.sixik.unigui.xaml.text;

import java.util.*;

/**
 * Элементы языка, которые не виджеты: контракт, граф, функции, анимации, ресурсы и структуры. Схема о них не знает,
 * поэтому их состав и описания записаны здесь.
 */
final class XamlVocabulary {
    private static final Map<String, Tag> TAGS = new LinkedHashMap<>();
    private static final String NAME = "Name";

    static {
        tag("Component", "A widget with its own parameters, events and behavior.",
                List.of("Component.Contract", "Component.Graph", "Component.Functions", "Component.Animations",
                        "Component.Content"),
                NAME, "Tag other documents use to place this widget.",
                "Description", "Text shown in the palette.");
        tag("Component.Contract", "Parameters, variables and events of the widget.", List.of("Param", "Var", "Event"));
        tag("Component.Graph", "Behavior: nodes connected with wires.", List.of("Node", "Wire", "Comment"));
        tag("Component.Functions", "Functions the graph and bindings can call.", List.of("Function"));
        tag("Component.Animations", "Animations the graph can play.", List.of("Animation"));
        tag("Component.Content", "The visible part of the widget.", List.of());
        tag("Param", "Value set from outside and shown with {Param Name}.", List.of(),
                NAME, "Name used in {Param Name}.", "Type", "Type of the value.",
                "Default", "Value used until another one is set.", "Description", "Text shown in the inspector.");
        tag("Var", "Private value of the graph, shown with {Var Name}.", List.of(),
                NAME, "Name used in {Var Name}.", "Type", "Type of the value.",
                "Default", "Initial value.", "Description", "Note for the author.");
        tag("Event", "Event of the widget.", List.of(),
                NAME, "Name of the event.", "Direction", "Out is sent to the parent, In is called from outside.",
                "Args", "Arguments as name:type, separated with commas.",
                "Coalesce", "Merges incoming events of one frame.", "Description", "Note for the author.");
        tag("Function", "Graph that runs at once and returns values.", List.of("Var", "Node", "Wire", "Comment"),
                NAME, "Name used in {Function Name} and in Function.Call.",
                "Inputs", "Inputs as name:type, separated with commas.",
                "Outputs", "Outputs as name:type, separated with commas.",
                "Pure", "true when the function only computes a value and can be bound to a property.",
                "Description", "Note for the author.");
        tag("Node", "Step of the graph.", List.of(),
                "Id", "Name wires use to refer to the node.", "Type", "What the node does.",
                "X", "Horizontal position in the graph editor.", "Y", "Vertical position in the graph editor.");
        tag("Wire", "Connection between two nodes.", List.of(),
                "From", "Output as node.pin.", "To", "Input as node.pin.");
        tag("Comment", "Frame around nodes; does not affect the graph.", List.of(),
                "Id", "Name of the frame.", "Text", "Title of the frame.", "X", "Left edge.", "Y", "Top edge.",
                "Width", "Width of the frame.", "Height", "Height of the frame.");
        tag("Animation", "Values of widgets that change over time.", List.of("Track"),
                NAME, "Name used by the Animation nodes.");
        tag("Track", "One property of one widget.", List.of("Key"),
                "Target", "id of the widget.", "Property", "Property that changes.");
        tag("Key", "Value at a moment.", List.of(),
                "Time", "Seconds from the start.", "Value", "Value written like the attribute.",
                "Easing", "How the value approaches this key.");
        tag("Resources", "Values and styles the widgets inside can use.", List.of("Style", "String", "Color", "Size", "Resource"));
        tag("Style", "Set of property values widgets share.", List.of("Setter"),
                "Key", "Name used in Style=\"...\".", "TargetType", "Widget the style is for.",
                "BasedOn", "Style whose values are taken first.");
        tag("Setter", "One value of the style.", List.of(),
                "Property", "Property of the widget.", "Value", "Value written like the attribute.");
        tag("RichText", "Formatted text instead of the text attribute.", List.of("Run"));
        tag("Run", "A text range with optional formatting.", List.of(),
                "text", "Text, {Binding path}, {Param name}, {Var name}, {Translate key} or {Icon texture}.",
                "font", "Font file or registered ID.",
                "fontSize", "Size in UI pixels.", "color", "Text color in #RRGGBB or #RRGGBBAA.");
        tag("String", "Named value used with {StaticResource Key}.", List.of(),
                "Key", "Name used in {StaticResource Key}.");
        tag("Color", "Color in #RRGGBB or #RRGGBBAA format.", List.of(),
                "Key", "Name used in {StaticResource Key}.");
        tag("Size", "Finite size in logical units.", List.of(),
                "Key", "Name used in {StaticResource Key}.");
        tag("Resource", "Texture or shader identifier.", List.of(),
                "Key", "Name used in {StaticResource Key}.");
        tag("Struct", "Data type of the project.", List.of("Field"), NAME, "Name used as struct:Name.");
        tag("Field", "Field of the struct.", List.of(),
                NAME, "Name of the field.", "Type", "Type of the value.");
    }

    private XamlVocabulary() {
    }

    private static void tag(String name, String description, List<String> children, String... attributes) {
        List<Attribute> list = new ArrayList<>();
        for (int i = 0; i < attributes.length; i += 2) list.add(new Attribute(attributes[i], attributes[i + 1]));
        TAGS.put(name, new Tag(name, description, List.copyOf(list), children));
    }

    /**
     * Описание элемента по его месту: {@code <Event>} в контракте — событие, а в другом месте может быть виджетом.
     *
     * @param element элемент
     * @return описание или пусто, если это виджет или его слот
     */
    static Optional<Tag> of(XamlText.Element element) {
        if (element == null) return Optional.empty();
        String local = element.local();
        if (element.property() && element.member().equals("Resources")) return find("Resources");
        if (element.property() && element.member().equals("RichText")) return find("RichText");
        if (element.parent() == null) {
            return local.equals("Component") || local.equals("Struct") ? find(local) : Optional.empty();
        }
        return of(element.parent()).filter(parent -> parent.children().contains(local)).flatMap(parent -> find(local));
    }

    static Optional<Tag> find(String name) {
        return Optional.ofNullable(TAGS.get(name));
    }

    /**
     * Элемент языка.
     */
    record Tag(String name, String description, List<Attribute> attributes, List<String> children) {
        /**
         * @return могут ли внутри лежать виджеты
         */
        boolean holdsWidgets() {
            return name.equals("Component") || name.equals("Component.Content");
        }

        Optional<Attribute> attribute(String attribute) {
            return attributes.stream().filter(item -> item.name().equals(attribute)).findFirst();
        }
    }

    /**
     * Атрибут элемента языка.
     */
    record Attribute(String name, String description) {
    }
}
