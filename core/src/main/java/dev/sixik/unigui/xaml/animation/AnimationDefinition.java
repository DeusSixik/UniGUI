package dev.sixik.unigui.xaml.animation;

import dev.sixik.unigui.xaml.SourceLocation;
import dev.sixik.unigui.xaml.UiContent;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.UiProperty;
import dev.sixik.unigui.xaml.UiValue;
import dev.sixik.unigui.xaml.load.XamlLoadException;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.regex.Pattern;

/**
 * Анимация виджета: {@code <Animation>} внутри {@code Component.Animations}. Дорожка меняет одно свойство одного
 * виджета тела, ключи задают значения во времени:
 *
 * <pre>{@code
 * <Component.Animations>
 *     <Animation Name="Appear">
 *         <Track Target="window" Property="opacity">
 *             <Key Time="0" Value="0"/>
 *             <Key Time="0.25" Value="1" Easing="cubic-out"/>
 *         </Track>
 *     </Animation>
 * </Component.Animations>
 * }</pre>
 *
 * <p>Значение ключа пишется так же, как само свойство в документе. Длительность анимации — время последнего ключа.</p>
 *
 * @param name     имя
 * @param tracks   дорожки по порядку документа
 * @param location место в документе
 */
public record AnimationDefinition(String name, List<Track> tracks, SourceLocation location) {
    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    public AnimationDefinition {
        tracks = List.copyOf(tracks);
    }

    /**
     * Дорожка: свойство одного виджета.
     *
     * @param target   {@code id} виджета
     * @param property имя свойства
     * @param keys     ключи по возрастанию времени
     * @param location место в документе
     */
    public record Track(String target, String property, List<Key> keys, SourceLocation location) {
        public Track {
            List<Key> sorted = new ArrayList<>(keys);
            sorted.sort(Comparator.comparingDouble(Key::time));
            keys = List.copyOf(sorted);
        }

        /**
         * @return время последнего ключа
         */
        public float duration() {
            return keys.isEmpty() ? 0.0f : keys.get(keys.size() - 1).time();
        }

        /**
         * @param time время
         * @return ключ ровно в это время или пусто
         */
        public Optional<Key> key(float time) {
            return keys.stream().filter(key -> key.time() == time).findFirst();
        }
    }

    /**
     * Ключ: значение свойства в момент времени.
     *
     * @param time     секунды от начала
     * @param value    значение в записи документа
     * @param easing   кривая перехода от прошлого ключа к этому, см. {@link Curves}
     * @param location место в документе
     */
    public record Key(float time, String value, String easing, SourceLocation location) {
    }

    /**
     * @return длительность в секундах
     */
    public float duration() {
        float duration = 0.0f;
        for (Track track : tracks) duration = Math.max(duration, track.duration());
        return duration;
    }

    /**
     * @param target   {@code id} виджета
     * @param property имя свойства
     * @return дорожка или пусто
     */
    public Optional<Track> track(String target, String property) {
        return tracks.stream().filter(track -> track.target().equals(target) && track.property().equals(property))
                .findFirst();
    }

    /**
     * Читает {@code Component.Animations}.
     *
     * @param property свойство-элемент компонента
     * @param fail     создаёт ошибку с местом в документе
     * @return анимации по порядку
     */
    public static List<AnimationDefinition> read(UiProperty property,
                                                 BiFunction<SourceLocation, String, XamlLoadException> fail) {
        if (property.value() instanceof UiValue.Literal blank && blank.text().isBlank()) return List.of();
        if (!(property.value() instanceof UiValue.Elements elements)) {
            throw fail.apply(property.location(), "Component.Animations must contain <Animation> elements.");
        }
        List<AnimationDefinition> animations = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (UiNode node : elements(elements.content(), "Animation", "Component.Animations", property.location(), fail)) {
            AnimationDefinition animation = read(node, fail);
            if (!names.add(animation.name())) {
                throw fail.apply(node.location(), "Animation '" + animation.name() + "' is declared twice.");
            }
            animations.add(animation);
        }
        return animations;
    }

    private static AnimationDefinition read(UiNode node, BiFunction<SourceLocation, String, XamlLoadException> fail) {
        attributes(node, Set.of("Name"), fail);
        String name = node.attributeText("Name", "").trim();
        if (!IDENTIFIER.matcher(name).matches()) {
            throw fail.apply(node.location(), "'" + name + "' is not a valid animation name. Use letters, digits and "
                    + "underscores, starting with a letter.");
        }
        String owner = "Animation '" + name + "'";
        List<Track> tracks = new ArrayList<>();
        Set<String> taken = new HashSet<>();
        for (UiNode child : elements(node.content(), "Track", owner, node.location(), fail)) {
            Track track = track(child, owner, fail);
            if (!taken.add(track.target() + "\n" + track.property())) {
                throw fail.apply(child.location(), owner + " has two tracks for " + track.target() + "."
                        + track.property() + ".");
            }
            tracks.add(track);
        }
        return new AnimationDefinition(name, tracks, node.location());
    }

    private static Track track(UiNode node, String owner, BiFunction<SourceLocation, String, XamlLoadException> fail) {
        attributes(node, Set.of("Target", "Property"), fail);
        String target = node.attributeText("Target", "").trim();
        String property = node.attributeText("Property", "").trim();
        if (target.isEmpty() || property.isEmpty()) {
            throw fail.apply(node.location(), owner + ": <Track> requires Target and Property.");
        }
        List<Key> keys = new ArrayList<>();
        Set<Float> times = new HashSet<>();
        for (UiNode child : elements(node.content(), "Key", owner + ": <Track>", node.location(), fail)) {
            attributes(child, Set.of("Time", "Value", "Easing"), fail);
            float time;
            try {
                time = Float.parseFloat(child.attributeText("Time", "").trim());
            } catch (NumberFormatException failure) {
                time = Float.NaN;
            }
            if (!Float.isFinite(time) || time < 0.0f) {
                throw fail.apply(child.location(), owner + ": Key Time must be a number of seconds, 0 or more.");
            }
            String value = child.attributeText("Value").orElseThrow(
                    () -> fail.apply(child.location(), owner + ": <Key> requires Value."));
            if (!times.add(time)) {
                throw fail.apply(child.location(), owner + ": " + target + "." + property + " has two keys at " + time + ".");
            }
            String easing = child.attributeText("Easing", "").trim();
            try {
                Curves.parse(easing);
            } catch (IllegalArgumentException failure) {
                throw fail.apply(child.location(), owner + ": " + failure.getMessage());
            }
            keys.add(new Key(time, value, easing.isEmpty() ? Curves.LINEAR : easing, child.location()));
        }
        return new Track(target, property, keys, node.location());
    }

    private static List<UiNode> elements(List<UiContent> content, String element, String owner, SourceLocation at,
                                         BiFunction<SourceLocation, String, XamlLoadException> fail) {
        List<UiNode> found = new ArrayList<>();
        for (UiContent item : content) {
            if (item instanceof UiContent.Text text) {
                if (!text.blank()) throw fail.apply(at, owner + " cannot contain text.");
            } else if (item instanceof UiNode node) {
                if (!node.type().local().equals(element)) {
                    throw fail.apply(node.location(), owner + " can hold <" + element + ">, got <"
                            + node.type().qualified() + ">.");
                }
                found.add(node);
            }
        }
        return found;
    }

    private static void attributes(UiNode node, Set<String> allowed,
                                   BiFunction<SourceLocation, String, XamlLoadException> fail) {
        for (UiProperty property : node.properties()) {
            if (property.owner() != null || !allowed.contains(property.name().local())) {
                throw fail.apply(property.location(), "Unknown attribute '" + property.displayName() + "' on <"
                        + node.type().local() + ">. Allowed: " + String.join(", ", new java.util.TreeSet<>(allowed)) + ".");
            }
            if (!(property.value() instanceof UiValue.Literal)) {
                throw fail.apply(property.location(), "'" + property.displayName() + "' must be plain text.");
            }
        }
    }
}
