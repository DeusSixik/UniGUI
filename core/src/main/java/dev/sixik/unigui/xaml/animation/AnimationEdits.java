package dev.sixik.unigui.xaml.animation;

import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.UiName;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.edit.Edit;
import dev.sixik.unigui.xaml.edit.ElementListEdit;
import dev.sixik.unigui.xaml.load.XamlLoadException;
import dev.sixik.unigui.xaml.logic.GraphSource;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Правки анимаций виджета ({@code Component.Animations}): анимации, дорожки и ключи. Переименования — в
 * {@link dev.sixik.unigui.xaml.component.Renames}, потому что они затрагивают ноды графа.
 */
public final class AnimationEdits {
    private static final String OWNER = "Component";
    private static final String MEMBER = "Animations";

    private AnimationEdits() {
    }

    /**
     * Читает анимации документа.
     *
     * @param root корень документа
     * @return анимации по порядку или пустой список, если раздел сейчас не читается
     */
    public static List<AnimationDefinition> all(UiNode root) {
        for (var property : root.properties()) {
            if (property.owner() == null || !property.name().local().equals(MEMBER)) continue;
            try {
                return AnimationDefinition.read(property, (at, message) -> new XamlLoadException(message, at, null));
            } catch (XamlLoadException broken) {
                return List.of(); // об ошибке говорит проверка документа
            }
        }
        return List.of();
    }

    /**
     * @param root корень документа
     * @param name имя
     * @return анимация или пусто
     */
    public static Optional<AnimationDefinition> find(UiNode root, String name) {
        return all(root).stream().filter(animation -> animation.name().equals(name)).findFirst();
    }

    /**
     * @param root корень документа
     * @param base основа имени
     * @return свободное имя вида {@code Animation1}
     */
    public static String freshName(UiNode root, String base) {
        List<String> used = all(root).stream().map(AnimationDefinition::name).toList();
        for (int i = 1; ; i++) if (!used.contains(base + i)) return base + i;
    }

    /**
     * @param root корень документа
     * @param name имя новой анимации
     * @return правка
     */
    public static Edit add(UiNode root, String name) {
        return edit(root, "Add animation " + name, items -> {
            if (index(items, name) >= 0) throw new IllegalArgumentException("Animation '" + name + "' already exists.");
            items.add(UiNode.of("Animation").set("Name", name));
        }, null);
    }

    /**
     * Добавляет копию анимации.
     *
     * @param root корень документа
     * @param name имя исходной анимации
     * @param copy имя копии
     * @return правка
     */
    public static Edit duplicate(UiNode root, String name, String copy) {
        return edit(root, "Duplicate animation " + name, items -> {
            int index = require(items, name);
            items.add(index + 1, ((UiNode) items.get(index)).copy().set("Name", copy));
        }, null);
    }

    /**
     * @param root корень документа
     * @param name имя удаляемой анимации
     * @return правка
     */
    public static Edit remove(UiNode root, String name) {
        return edit(root, "Remove animation " + name, items -> items.remove(require(items, name)), null);
    }

    /**
     * Меняет только объявление. Ссылки из графа исправляет {@code Renames.animation}.
     *
     * @param root    корень документа
     * @param oldName прежнее имя
     * @param newName новое имя
     * @return правка
     */
    public static Edit renameDeclaration(UiNode root, String oldName, String newName) {
        return edit(root, "Rename animation " + oldName, items -> {
            if (index(items, newName) >= 0)
                throw new IllegalArgumentException("Animation '" + newName + "' already exists.");
            int index = require(items, oldName);
            items.set(index, ((UiNode) items.get(index)).copy().set("Name", newName));
        }, null);
    }

    /**
     * Ставит ключ: меняет значение того, что уже стоит в это время, или добавляет новый. Дорожка создаётся сама.
     *
     * @param root      корень документа
     * @param animation имя анимации
     * @param target    {@code id} виджета
     * @param property  свойство
     * @param time      время
     * @param value     значение
     * @return правка; соседние правки одного ключа отменяются одним шагом
     */
    public static Edit setKey(UiNode root, String animation, String target, String property, float time, String value) {
        String at = number(time);
        return tracks(root, animation, "Set key of " + target + "." + property, items -> {
            UiNode track = track(items, target, property);
            List<UiContent> keys = new ArrayList<>(track == null ? List.of() : track.content());
            int index = key(keys, time);
            if (index >= 0) {
                keys.set(index, ((UiNode) keys.get(index)).copy().set("Value", value));
            } else {
                keys.add(place(keys, time), UiNode.of("Key").set("Time", at).set("Value", value));
            }
            UiNode base = track == null ? UiNode.of("Track").set("Target", target).set("Property", property) : track;
            UiNode next = GraphSource.withContent(base, keys);
            if (track == null) items.add(next);
            else items.set(items.indexOf(track), next);
        }, "key/" + target + "." + property + "/" + at);
    }

    /**
     * Переносит ключ по времени. Ключ, стоявший на новом месте, заменяется.
     *
     * @param root      корень документа
     * @param animation имя анимации
     * @param target    {@code id} виджета
     * @param property  свойство
     * @param from      прежнее время
     * @param to        новое время
     * @return правка
     */
    public static Edit moveKey(UiNode root, String animation, String target, String property, float from, float to) {
        return keys(root, animation, target, property, "Move key of " + target + "." + property, keys -> {
            int index = requireKey(keys, from);
            UiNode moved = ((UiNode) keys.remove(index)).copy().set("Time", number(to));
            int taken = key(keys, to);
            if (taken >= 0) keys.remove(taken);
            keys.add(place(keys, to), moved);
        });
    }

    /**
     * @param root      корень документа
     * @param animation имя анимации
     * @param target    {@code id} виджета
     * @param property  свойство
     * @param time      время ключа
     * @param easing    кривая подхода к ключу, см. {@link Curves}
     * @return правка
     */
    public static Edit setEasing(UiNode root, String animation, String target, String property, float time, String easing) {
        return keys(root, animation, target, property, "Set easing of " + target + "." + property, keys -> {
            int index = requireKey(keys, time);
            UiNode copy = ((UiNode) keys.get(index)).copy();
            if (easing.isBlank() || easing.equals(Curves.LINEAR)) copy.remove(null, UiName.of("Easing"));
            else copy.set("Easing", easing);
            keys.set(index, copy);
        });
    }

    /**
     * Убирает ключ; вместе с последним ключом уходит и дорожка.
     *
     * @param root      корень документа
     * @param animation имя анимации
     * @param target    {@code id} виджета
     * @param property  свойство
     * @param time      время ключа
     * @return правка
     */
    public static Edit removeKey(UiNode root, String animation, String target, String property, float time) {
        return keys(root, animation, target, property, "Remove key of " + target + "." + property,
                keys -> keys.remove(requireKey(keys, time)));
    }

    /**
     * @param root      корень документа
     * @param animation имя анимации
     * @param target    {@code id} виджета
     * @param property  свойство
     * @return правка, которая убирает дорожку
     */
    public static Edit removeTrack(UiNode root, String animation, String target, String property) {
        return tracks(root, animation, "Remove track " + target + "." + property,
                items -> items.remove(requireTrack(items, target, property)), null);
    }

    /**
     * @param root    корень документа
     * @param targets имена виджетов
     * @return имена анимаций, где есть дорожки этих виджетов
     */
    public static List<String> using(UiNode root, Collection<String> targets) {
        return all(root).stream().filter(animation -> animation.tracks().stream()
                .anyMatch(track -> targets.contains(track.target()))).map(AnimationDefinition::name).toList();
    }

    /**
     * @param root    корень документа
     * @param targets имена виджетов
     * @return правка, которая убирает дорожки этих виджетов из всех анимаций
     */
    public static Edit removeTracks(UiNode root, Collection<String> targets) {
        return eachTrack(root, "Remove tracks", track -> targets.contains(track.attributeText("Target", "")) ? null : track);
    }

    /**
     * @param root    корень документа
     * @param oldName прежнее имя виджета
     * @param newName новое имя виджета
     * @return правка, которая переводит дорожки на новое имя
     */
    public static Edit retarget(UiNode root, String oldName, String newName) {
        return eachTrack(root, "Rename in animations", track -> oldName.equals(track.attributeText("Target", ""))
                ? track.copy().set("Target", newName) : track);
    }

    private static Edit eachTrack(UiNode root, String label, java.util.function.UnaryOperator<UiNode> change) {
        return edit(root, label, items -> {
            for (int i = 0; i < items.size(); i++) {
                if (!(items.get(i) instanceof UiNode animation)) continue;
                List<UiContent> tracks = new ArrayList<>();
                for (UiContent item : animation.content()) {
                    UiContent next = item instanceof UiNode track ? change.apply(track) : item;
                    if (next != null) tracks.add(next);
                }
                items.set(i, GraphSource.withContent(animation, tracks));
            }
        }, null);
    }

    private static Edit keys(UiNode root, String animation, String target, String property, String label,
                             Consumer<List<UiContent>> change) {
        return tracks(root, animation, label, items -> {
            UiNode track = requireTrack(items, target, property);
            List<UiContent> keys = new ArrayList<>(track.content());
            change.accept(keys);
            int index = items.indexOf(track);
            if (keys.stream().anyMatch(UiNode.class::isInstance))
                items.set(index, GraphSource.withContent(track, keys));
            else items.remove(index);
        }, null);
    }

    private static Edit tracks(UiNode root, String animation, String label, Consumer<List<UiContent>> change,
                               String mergeKey) {
        return edit(root, label, items -> {
            int index = require(items, animation);
            UiNode node = (UiNode) items.get(index);
            List<UiContent> tracks = new ArrayList<>(node.content());
            change.accept(tracks);
            items.set(index, GraphSource.withContent(node, tracks));
        }, mergeKey == null ? null : "animation/" + animation + "/" + mergeKey);
    }

    private static Edit edit(UiNode root, String label, ElementListEdit.Change change, String mergeKey) {
        return ElementListEdit.of(root, OWNER, MEMBER, label, change, AnimationEdits::verify, mergeKey);
    }

    private static Optional<String> verify(UiNode root) {
        try {
            ComponentDefinition.parse("edit", UiDocument.of(root));
            return Optional.empty();
        } catch (XamlLoadException failure) {
            return Optional.of(failure.getMessage());
        }
    }

    private static int require(List<UiContent> items, String name) {
        int index = index(items, name);
        if (index < 0) throw new IllegalArgumentException("No animation '" + name + "'.");
        return index;
    }

    private static int index(List<UiContent> items, String name) {
        for (int i = 0; i < items.size(); i++) {
            if (items.get(i) instanceof UiNode node && name.equals(node.attributeText("Name", ""))) return i;
        }
        return -1;
    }

    private static UiNode requireTrack(List<UiContent> items, String target, String property) {
        UiNode track = track(items, target, property);
        if (track == null) throw new IllegalArgumentException("No track for " + target + "." + property + ".");
        return track;
    }

    private static UiNode track(List<UiContent> items, String target, String property) {
        for (UiContent item : items) {
            if (item instanceof UiNode node && target.equals(node.attributeText("Target", ""))
                    && property.equals(node.attributeText("Property", ""))) return node;
        }
        return null;
    }

    private static int requireKey(List<UiContent> keys, float time) {
        int index = key(keys, time);
        if (index < 0) throw new IllegalArgumentException("No key at " + number(time) + ".");
        return index;
    }

    private static int key(List<UiContent> keys, float time) {
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) instanceof UiNode node && time(node) == time) return i;
        }
        return -1;
    }

    /**
     * Место, на котором ключи останутся по возрастанию времени.
     */
    private static int place(List<UiContent> keys, float time) {
        for (int i = 0; i < keys.size(); i++) {
            if (keys.get(i) instanceof UiNode node && time(node) > time) return i;
        }
        return keys.size();
    }

    private static float time(UiNode key) {
        return Float.parseFloat(key.attributeText("Time", "0").trim());
    }

    /**
     * @param time секунды
     * @return время, каким его пишут в документ: с точностью до миллисекунды
     */
    public static String number(float time) {
        float rounded = round(time);
        return rounded == Math.rint(rounded) ? Integer.toString((int) rounded) : Float.toString(rounded);
    }

    /**
     * @param time секунды
     * @return время с точностью до миллисекунды: таким же его прочитают из документа
     */
    public static float round(float time) {
        return Math.round(time * 1000.0f) / 1000.0f;
    }
}
