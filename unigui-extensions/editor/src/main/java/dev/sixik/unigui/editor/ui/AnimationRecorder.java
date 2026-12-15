package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.animation.AnimationDefinition;
import dev.sixik.unigui.xaml.animation.AnimationEdits;
import dev.sixik.unigui.xaml.animation.AnimationTracks;
import dev.sixik.unigui.xaml.component.Promotions;
import dev.sixik.unigui.xaml.component.Renames;
import dev.sixik.unigui.xaml.component.WidgetVariables;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.schema.LoadContext;
import dev.sixik.unigui.xaml.schema.PropertyInfo;

import java.util.Map;
import java.util.Optional;

/**
 * Ключи выбранного виджета в показанный момент анимации: запись значения, чтение того, что видно сейчас, и кнопка
 * ключа у строки инспектора.
 */
final class AnimationRecorder {
    private final EditorSession session;
    private final AnimationView view;

    /**
     * @param session сессия документа
     * @param view    правимая анимация
     */
    AnimationRecorder(EditorSession session, AnimationView view) {
        this.session = session;
        this.view = view;
    }

    private static Optional<String> base(UiNode node, PropertyInfo<?, ?> info) {
        return node.attributeText(info.name()).or(() -> Optional.ofNullable(info.defaultValue()))
                .filter(text -> !text.isBlank());
    }

    private UiNode root() {
        return session.document().root();
    }

    /**
     * @return правимая анимация; пусто, если её не выбрали или уже удалили
     */
    Optional<AnimationDefinition> animation() {
        return view.active() ? AnimationEdits.find(root(), view.name()) : Optional.empty();
    }

    /**
     * @param node     узел виджета
     * @param property свойство
     * @return свойство схемы, если ему можно поставить ключ; привязанным значением управляет контракт
     */
    Optional<PropertyInfo<?, ?>> property(UiNode node, String property) {
        if (UiEdits.isComponentRoot(root(), node) || Promotions.binding(node, property).isPresent())
            return Optional.empty();
        PropertyInfo<?, ?> found = session.schema().type(node.type()).map(type -> type.property(property).orElse(null)).orElse(null);
        return found != null && AnimationTracks.animatable(found) ? Optional.of(found) : Optional.empty();
    }

    /**
     * @param node     узел виджета
     * @param property свойство
     * @return дорожка свойства в правимой анимации
     */
    Optional<AnimationDefinition.Track> track(UiNode node, String property) {
        String target = WidgetVariables.name(node).orElse("");
        return target.isEmpty() ? Optional.empty() : animation().flatMap(found -> found.track(target, property));
    }

    /**
     * Значение, которое видно в показанный момент: с дорожки, а без неё обычное значение виджета.
     *
     * @param node     узел виджета
     * @param property свойство
     * @return текст значения; пусто, если у свойства нет ни значения, ни значения по умолчанию
     */
    Optional<String> value(UiNode node, String property) {
        PropertyInfo<?, ?> info = property(node, property).orElse(null);
        if (info == null) return Optional.empty();
        return track(node, property).flatMap(track -> AnimationTracks.textAt(track, info, view.time(), LoadContext.DEFAULT))
                .or(() -> base(node, info));
    }

    /**
     * Ставит ключ в показанный момент. Безымянный виджет получает имя; у новой дорожки, начатой не с нуля, появляется
     * и начальный ключ с обычным значением, иначе двигаться было бы не от чего.
     *
     * @param node   узел виджета
     * @param values значения по именам свойств
     * @return {@code true}, если ключи поставлены
     */
    boolean record(UiNode node, Map<String, String> values) {
        if (!view.active()) return false;
        boolean simple = values.size() == 1 && track(node, values.keySet().iterator().next()).isPresent();
        // Правка готовой дорожки идёт без транзакции: тогда набор числа по цифрам отменяется одним шагом.
        if (simple) return write(node, values);
        return session.transaction("Set key", () -> {
            if (WidgetVariables.name(node).isEmpty()
                    && !Renames.widget(session, node, WidgetVariables.freshName(root(), node))) return false;
            return write(node, values);
        });
    }

    private boolean write(UiNode node, Map<String, String> values) {
        String target = WidgetVariables.name(node).orElseThrow();
        for (Map.Entry<String, String> value : values.entrySet()) {
            PropertyInfo<?, ?> info = property(node, value.getKey()).orElse(null);
            if (info == null) return false;
            String start = view.time() > 0.0f && track(node, value.getKey()).isEmpty() ? base(node, info).orElse("") : "";
            if (!start.isEmpty() && !set(target, value.getKey(), 0.0f, start)) return false;
            if (!set(target, value.getKey(), view.time(), value.getValue())) return false;
        }
        return true;
    }

    private boolean set(String target, String property, float time, String value) {
        return session.apply(AnimationEdits.setKey(root(), view.name(), target, property, time, value));
    }

    /**
     * Кнопка ключа: убирает ключ, стоящий в показанный момент, или ставит новый с тем значением, которое сейчас видно.
     *
     * @param node     узел виджета
     * @param property свойство
     * @return {@code true}, если документ изменён
     */
    boolean toggle(UiNode node, String property) {
        if (track(node, property).flatMap(track -> track.key(view.time())).isPresent()) {
            return session.apply(AnimationEdits.removeKey(root(), view.name(), WidgetVariables.name(node).orElseThrow(),
                    property, view.time()));
        }
        return value(node, property).filter(text -> record(node, Map.of(property, text))).isPresent();
    }
}
