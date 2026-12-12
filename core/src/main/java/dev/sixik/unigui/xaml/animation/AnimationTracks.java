package dev.sixik.unigui.xaml.animation;

import dev.sixik.unigui.api.animation.DiscreteKeyframe;
import dev.sixik.unigui.api.animation.Interpolators;
import dev.sixik.unigui.api.animation.Keyframe;
import dev.sixik.unigui.api.animation.PropertyAccessor;
import dev.sixik.unigui.api.animation.PropertyTrack;
import dev.sixik.unigui.api.animation.SplineKeyframe;
import dev.sixik.unigui.api.animation.Storyboard;
import dev.sixik.unigui.api.animation.StoryboardPlayer;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.SizeValue;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.UiDiagnostic;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.PropertyInfo;
import dev.sixik.unigui.xaml.schema.Schema;
import dev.sixik.unigui.xaml.schema.ValueKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;

/**
 * Дорожки документа на языке {@link Storyboard}: значения ключей читаются конвертером свойства из схемы, поэтому
 * анимировать можно всё, что пишется атрибутом. Числа, цвета, отступы и размеры в одних единицах меняются плавно,
 * остальное — скачком в момент ключа.
 */
public final class AnimationTracks {
    private static final Set<String> FIXED = Set.of("id", "class", "styleClass", "style", "key");

    private AnimationTracks() {
    }

    /**
     * @param property свойство схемы
     * @return {@code true}, если свойству можно поставить ключ
     */
    public static boolean animatable(PropertyInfo<?, ?> property) {
        return property.kind() != ValueKind.BINDING_OR_ACTION && !FIXED.contains(property.name());
    }

    /**
     * Находит свойство дорожки по дереву документа.
     *
     * @param body   корень дерева виджетов
     * @param schema схема
     * @param track  дорожка
     * @return свойство или пусто, если виджета или свойства нет
     */
    public static Optional<PropertyInfo<?, ?>> property(UiNode body, Schema schema, AnimationDefinition.Track track) {
        return target(body, track).flatMap(node -> schema.type(node.type()))
                .flatMap(type -> type.property(track.property()).map(found -> (PropertyInfo<?, ?>) found));
    }

    private static Optional<UiNode> target(UiNode body, AnimationDefinition.Track track) {
        return WidgetVariables.inside(body).stream()
                .filter(node -> WidgetVariables.name(node).filter(track.target()::equals).isPresent()).findFirst();
    }

    /**
     * Проверяет, что дорожкам есть что менять и значения ключей читаются.
     *
     * @param animation анимация
     * @param body      корень дерева виджетов
     * @param schema    схема
     * @return найденные ошибки
     */
    public static List<UiDiagnostic> check(AnimationDefinition animation, UiNode body, Schema schema) {
        List<UiDiagnostic> problems = new ArrayList<>();
        String where = "Animation '" + animation.name() + "'";
        for (AnimationDefinition.Track track : animation.tracks()) {
            if (target(body, track).isEmpty()) {
                problems.add(new UiDiagnostic(where + " refers to widget '" + track.target()
                        + "' which is not in the tree.", track.location()));
                continue;
            }
            PropertyInfo<?, ?> property = property(body, schema, track).orElse(null);
            if (property == null || !animatable(property)) {
                problems.add(new UiDiagnostic(where + ": '" + track.target() + "' has no property '" + track.property()
                        + "' to animate.", track.location()));
                continue;
            }
            for (AnimationDefinition.Key key : track.keys()) {
                try {
                    property.convert(key.value(), LoadContext.DEFAULT);
                } catch (RuntimeException failure) {
                    problems.add(new UiDiagnostic(where + ": '" + key.value() + "' is not a valid value of "
                            + track.target() + "." + track.property() + ": " + failure.getMessage(), key.location()));
                }
            }
        }
        return problems;
    }

    /**
     * Значение свойства в момент времени — то, что увидит игрок.
     *
     * @param track    дорожка
     * @param property свойство
     * @param seconds  время
     * @param context  контекст загрузки
     * @return запись значения для документа или пусто, если её нет
     */
    public static Optional<String> textAt(AnimationDefinition.Track track, PropertyInfo<?, ?> property, float seconds,
                                          LoadContext context) {
        // Значение самого ключа показывается так, как его написал автор.
        Optional<String> written = track.key(seconds).map(AnimationDefinition.Key::value);
        if (written.isPresent() || track.keys().isEmpty() || !property.converter().canFormat()) return written;
        Object[] value = new Object[1];
        PropertyAccessor<Object> capture = accessor((widget, next) -> value[0] = next);
        try {
            new StoryboardPlayer(Storyboard.of(compile(track, property, context)), name -> null,
                    (source, widget) -> capture).seek(seconds);
        } catch (RuntimeException invalidValue) {
            return Optional.empty();
        }
        return value[0] == null ? Optional.empty() : Optional.of(format(property, value[0]));
    }

    @SuppressWarnings({"unchecked", "rawtypes"})
    private static String format(PropertyInfo property, Object value) {
        Object rounded = value instanceof Float number ? Math.round(number * 1000.0f) / 1000.0f : value;
        return property.converter().format(rounded);
    }

    static PropertyTrack<Object> compile(AnimationDefinition.Track track, PropertyInfo<?, ?> property,
                                         LoadContext context) {
        List<Keyframe<Object>> keys = new ArrayList<>();
        for (AnimationDefinition.Key key : track.keys()) {
            Object value = property.convert(key.value(), context);
            keys.add(Curves.step(key.easing()) ? new DiscreteKeyframe<>(key.time(), value)
                    : new SplineKeyframe<>(key.time(), value, Curves.parse(key.easing())));
        }
        return new PropertyTrack<>(track.target(), track.property(), keys, AnimationTracks::mix);
    }

    private static Object mix(Object from, Object to, float progress) {
        if (from instanceof Float a && to instanceof Float b) return lerp(a, b, progress);
        if (from instanceof Double a && to instanceof Double b) return a + (b - a) * progress;
        if (from instanceof Integer a && to instanceof Integer b) return Math.round(lerp(a, b, progress));
        if (from instanceof MutableColor a && to instanceof MutableColor b) {
            return new MutableColor(channel(a.r(), b.r(), progress), channel(a.g(), b.g(), progress),
                    channel(a.b(), b.b(), progress), channel(a.a(), b.a(), progress));
        }
        if (from instanceof EdgeInsets a && to instanceof EdgeInsets b) {
            return new EdgeInsets(lerp(a.left(), b.left(), progress), lerp(a.top(), b.top(), progress),
                    lerp(a.right(), b.right(), progress), lerp(a.bottom(), b.bottom(), progress));
        }
        if (from instanceof SizeValue a && to instanceof SizeValue b && a.unit() == b.unit()
                && (a.isPixels() || a.isPercent())) {
            // Кривая с выбросом за край не должна дать отрицательный размер.
            return new SizeValue(a.unit(), Math.max(0.0f, lerp(a.value(), b.value(), progress)));
        }
        return Interpolators.discrete().interpolate(from, to, progress);
    }

    private static float lerp(float from, float to, float progress) {
        return from + (to - from) * progress;
    }

    private static float channel(float from, float to, float progress) {
        return Math.max(0.0f, Math.min(1.0f, lerp(from, to, progress)));
    }

    /**
     * Записывает значения в виджет через свойство схемы.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    static PropertyAccessor<Object> writer(PropertyInfo property, LoadContext context) {
        return accessor((widget, value) -> {
            // Виджет может оставить цвет себе, а значения ключей общие на всю анимацию.
            Object own = value instanceof MutableColor color
                    ? new MutableColor(color.r(), color.g(), color.b(), color.a()) : value;
            property.set(widget, own, context);
        });
    }

    private static PropertyAccessor<Object> accessor(java.util.function.BiConsumer<Widget, Object> target) {
        return new PropertyAccessor<>() {
            @Override
            public Class<Object> valueType() {
                return Object.class;
            }

            @Override
            public Object get(Widget widget) {
                throw new UnsupportedOperationException("A track only writes.");
            }

            @Override
            public void set(Widget widget, Object value) {
                target.accept(widget, value);
            }
        };
    }
}
