package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.bind.XamlCommandRegistry;

import java.util.function.Consumer;

/**
 * Настройки загрузки документа.
 *
 * <p>Отличие от прежних опций: {@code bindingContext} по умолчанию {@code null}, и каждая загрузка получает
 * свой пустой контекст. Раньше значение по умолчанию было одним общим изменяемым объектом на весь процесс.</p>
 *
 * @param strictAttributes {@code true} — неизвестный атрибут это ошибка, {@code false} — он пропускается
 * @param maxDepth         максимальная глубина вложенности виджетов (корень имеет глубину 0)
 * @param textureResolver  превращает идентификатор текстуры в runtime-handle; {@code null} — простой резолвер
 * @param commands         именованные команды для {@code onClick} и {@code {Command}}; {@code null} — пустой набор
 * @param bindingContext   источники данных для {@code {Binding}}; {@code null} — пустой контекст на загрузку
 * @param extensions       доступные markup extension; {@code null} — {@link MarkupExtensionRegistry#DEFAULT}
 * @param nodeObserver     узнаёт, какой виджет создан из какого узла; {@code null} — никто
 * @param print            получает строки ноды {@code Debug.Print}; {@code null} — они идут в лог игры
 */
public record LoadOptions(
        boolean strictAttributes,
        int maxDepth,
        XamlTextureResolver textureResolver,
        XamlCommandRegistry commands,
        XamlBindingContext bindingContext,
        MarkupExtensionRegistry extensions,
        NodeObserver nodeObserver,
        Consumer<String> print) {
    /**
     * Строгая загрузка, глубина 128, всё остальное по умолчанию.
     */
    public static final LoadOptions DEFAULT = new LoadOptions(true, 128, null, null, null, null, null);

    public LoadOptions {
        if (maxDepth < 0) throw new IllegalArgumentException("maxDepth must not be negative");
        textureResolver = textureResolver == null ? XamlTextureResolver.DEFAULT : textureResolver;
        commands = commands == null ? XamlCommandRegistry.none() : commands;
        extensions = extensions == null ? MarkupExtensionRegistry.DEFAULT : extensions;
    }

    /**
     * Настройки, при которых нода {@code Debug.Print} пишет в лог игры.
     */
    public LoadOptions(boolean strictAttributes, int maxDepth, XamlTextureResolver textureResolver,
                       XamlCommandRegistry commands, XamlBindingContext bindingContext,
                       MarkupExtensionRegistry extensions, NodeObserver nodeObserver) {
        this(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, null);
    }

    /**
     * @return строгие настройки по умолчанию
     */
    public static LoadOptions strict() {
        return DEFAULT;
    }

    /**
     * @return настройки, при которых неизвестные атрибуты пропускаются
     */
    public static LoadOptions lenient() {
        return DEFAULT.strictAttributes(false);
    }

    public LoadOptions strictAttributes(boolean value) {
        return new LoadOptions(value, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, print);
    }

    public LoadOptions maxDepth(int value) {
        return new LoadOptions(strictAttributes, value, textureResolver, commands, bindingContext, extensions, nodeObserver, print);
    }

    public LoadOptions textureResolver(XamlTextureResolver value) {
        return new LoadOptions(strictAttributes, maxDepth, value, commands, bindingContext, extensions, nodeObserver, print);
    }

    public LoadOptions commands(XamlCommandRegistry value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, value, bindingContext, extensions, nodeObserver, print);
    }

    public LoadOptions bindingContext(XamlBindingContext value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, value, extensions, nodeObserver, print);
    }

    public LoadOptions extensions(MarkupExtensionRegistry value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, value, nodeObserver, print);
    }

    /**
     * Задаёт наблюдателя, которому загрузчик сообщает, какой виджет создан из какого узла. Нужен редакторам:
     * по нему выбранный в иерархии узел находится в живом дереве. Узлы шаблонов сообщаются для каждой строки.
     *
     * @param value наблюдатель или {@code null}
     * @return новые настройки
     */
    public LoadOptions nodeObserver(NodeObserver value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, value, print);
    }

    /**
     * Задаёт, куда граф пишет строки ноды {@code Debug.Print}, в том числе из вложенных компонентов.
     *
     * @param value получатель строк; {@code null} — лог игры
     * @return новые настройки
     */
    public LoadOptions print(Consumer<String> value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, value);
    }

    /**
     * Получает пары «узел разметки — созданный виджет» в порядке создания.
     */
    @FunctionalInterface
    public interface NodeObserver {
        /**
         * @param node   узел документа
         * @param widget виджет, созданный из узла (его свойства ещё не применены)
         */
        void created(UiNode node, Widget widget);
    }
}
