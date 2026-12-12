package dev.sixik.unigui.xaml;

import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.logic.GraphCompiler;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/** Типы множества, словаря и длинного целого: запись, приведение значений, соединение пинов. */
class CollectionTypesTest {
    @Test
    void theRecordedTypeNamesItsParts() {
        ParamType map = ParamType.parse("map:string:list:int");
        assertEquals(ParamType.Container.MAP, map.container());
        assertEquals(ParamType.STRING, map.key());
        assertEquals("list:int", map.element().name());
        assertEquals("map:string:list:int", map.name());
        assertEquals(ParamType.Container.SET, ParamType.parse("set:long").container());
        assertEquals(ParamType.Container.SINGLE, ParamType.LONG.container());
        assertFalse(map.textual());
        assertThrows(IllegalArgumentException.class, () -> ParamType.parse("map:string"));
        assertTrue(assertThrows(IllegalArgumentException.class, () -> ParamType.parse("map:color:int"))
                .getMessage().contains("key"));
    }

    @Test
    void valuesAreCopiedAndConverted() {
        List<Object> source = new ArrayList<>(List.of(1.0f, 1, 2));
        Object set = ParamType.parse("set:int").coerce(source);
        source.clear();
        assertEquals(Set.of(1, 2), set);
        assertThrows(UnsupportedOperationException.class, () -> ((Set<?>) set).clear());
        Map<Object, Object> prices = new LinkedHashMap<>();
        prices.put(1.0, 5);
        assertEquals(Map.of(1, 5.0f), ParamType.parse("map:int:float").coerce(prices));
        assertThrows(IllegalArgumentException.class, () -> ParamType.parse("map:int:float").coerce(List.of()));
        assertEquals(Map.of(), ParamType.parse("map:int:float").defaultValue());
    }

    @Test
    void aLongKeepsItsDigits() {
        assertEquals(9007199254740993L, ParamType.LONG.parse("9007199254740993", null));
        assertEquals(5L, ParamType.LONG.coerce(5));
        assertEquals(Integer.MAX_VALUE, ParamType.INT.coerce(1L << 40));
        assertEquals("9007199254740993", dev.sixik.unigui.xaml.edit.ValueEditing.normalize(
                dev.sixik.unigui.xaml.edit.ValueEditing.editorForType("long", null), "9007199254740993"));
    }

    @Test
    void onlyEqualCollectionsAreJoined() {
        assertTrue(GraphCompiler.connects("set:int", "set:int"));
        assertTrue(GraphCompiler.connects("set:int", "set"));
        assertFalse(GraphCompiler.connects("set:int", "list:int"));
        assertTrue(GraphCompiler.connects("map:string:int", "map:string:int"));
        assertTrue(GraphCompiler.connects("map:string:any", "map:string:int"));
        assertFalse(GraphCompiler.connects("map:string:int", "map:int:int"));
        assertTrue(GraphCompiler.connects("map:string:int", "object"));
        assertFalse(GraphCompiler.connects("map:string:int", "string"));
        assertTrue(GraphCompiler.connects("long", "float"));
    }
}
