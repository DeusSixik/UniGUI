package dev.sixik.unigui.xaml.logic;

import dev.sixik.unigui.xaml.logic.node.PinTypes;

/**
 * Записи типов коллекций для компилятора; сами ноды описаны классами ({@code node.builtin.CollectionNodes}).
 */
final class CollectionNodes {
    private CollectionNodes() {
    }

    static String kindOf(String type) {
        return PinTypes.kindOf(type);
    }

    static String elementOf(String type) {
        return PinTypes.elementOf(type);
    }

    static String keyOf(String type) {
        return PinTypes.keyOf(type);
    }

    static String declared(String type) {
        return PinTypes.declared(type);
    }
}
