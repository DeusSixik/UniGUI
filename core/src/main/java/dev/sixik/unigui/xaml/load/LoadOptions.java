package dev.sixik.unigui.xaml.load;

import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.bind.XamlBindingContext;
import dev.sixik.unigui.xaml.bind.XamlCommandRegistry;

import java.util.function.Consumer;
import java.util.function.Function;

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
 * @param contract         контракт мода, члены которого подмешиваются в контракт экрана; {@code null} — нет
 * @param fontResolver     поиск шрифта в пакете перед обращением к глобальному реестру
 * @param resources        внешняя область ресурсов, например из StylePack
 * @param arguments        значения параметров и переменных экрана-виджета до события {@code Construct}; {@code null} — нет
 */
public record LoadOptions(
        boolean strictAttributes,
        int maxDepth,
        XamlTextureResolver textureResolver,
        XamlCommandRegistry commands,
        XamlBindingContext bindingContext,
        MarkupExtensionRegistry extensions,
        NodeObserver nodeObserver,
        Consumer<String> print,
        dev.sixik.unigui.xaml.component.UiContract contract,
        dev.sixik.unigui.xaml.component.Args arguments,
        ResourceScope resources,
        Function<String, FontFace> fontResolver) {

    /** Настройки без собственного источника шрифтов. */
    public LoadOptions(boolean strictAttributes, int maxDepth, XamlTextureResolver textureResolver,
                       XamlCommandRegistry commands, XamlBindingContext bindingContext,
                       MarkupExtensionRegistry extensions, NodeObserver nodeObserver, Consumer<String> print,
                       dev.sixik.unigui.xaml.component.UiContract contract, dev.sixik.unigui.xaml.component.Args arguments,
                       ResourceScope resources) {
        this(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver,
                print, contract, arguments, resources, null);
    }

    /** Задаёт источник шрифтов для экрана и вложенных компонентов. */
    public LoadOptions fontResolver(Function<String, FontFace> resolver) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions,
                nodeObserver, print, contract, arguments, resources, resolver);
    }

    /** Настройки без внешнего словаря ресурсов. */
    public LoadOptions(boolean strictAttributes, int maxDepth, XamlTextureResolver textureResolver,
                       XamlCommandRegistry commands, XamlBindingContext bindingContext,
                       MarkupExtensionRegistry extensions, NodeObserver nodeObserver, Consumer<String> print,
                       dev.sixik.unigui.xaml.component.UiContract contract, dev.sixik.unigui.xaml.component.Args arguments) {
        this(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver,
                print, contract, arguments, ResourceScope.EMPTY);
    }

    /** Словарь пакета участвует в поиске после локальных ресурсов документа. */
    public LoadOptions resources(ResourceScope scope) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions,
                nodeObserver, print, contract, arguments, scope, fontResolver);
    }

    /**
     * Строгая загрузка, глубина 128, всё остальное по умолчанию.
     */
    public static final LoadOptions DEFAULT = new LoadOptions(true, 128, null, null, null, null, null);

    public LoadOptions {
        if (resources == null) resources = ResourceScope.EMPTY;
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
     * Настройки без контракта мода.
     */
    public LoadOptions(boolean strictAttributes, int maxDepth, XamlTextureResolver textureResolver,
                       XamlCommandRegistry commands, XamlBindingContext bindingContext,
                       MarkupExtensionRegistry extensions, NodeObserver nodeObserver, Consumer<String> print) {
        this(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, print, null, null);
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
        return new LoadOptions(value, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, print, contract, arguments, resources, fontResolver);
    }

    public LoadOptions maxDepth(int value) {
        return new LoadOptions(strictAttributes, value, textureResolver, commands, bindingContext, extensions, nodeObserver, print, contract, arguments, resources, fontResolver);
    }

    public LoadOptions textureResolver(XamlTextureResolver value) {
        return new LoadOptions(strictAttributes, maxDepth, value, commands, bindingContext, extensions, nodeObserver, print, contract, arguments, resources, fontResolver);
    }

    public LoadOptions commands(XamlCommandRegistry value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, value, bindingContext, extensions, nodeObserver, print, contract, arguments, resources, fontResolver);
    }

    public LoadOptions bindingContext(XamlBindingContext value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, value, extensions, nodeObserver, print, contract, arguments, resources, fontResolver);
    }

    public LoadOptions extensions(MarkupExtensionRegistry value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, value, nodeObserver, print, contract, arguments, resources, fontResolver);
    }

    /**
     * Задаёт наблюдателя, которому загрузчик сообщает, какой виджет создан из какого узла. Нужен редакторам:
     * по нему выбранный в иерархии узел находится в живом дереве. Узлы шаблонов сообщаются для каждой строки.
     *
     * @param value наблюдатель или {@code null}
     * @return новые настройки
     */
    public LoadOptions nodeObserver(NodeObserver value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, value, print, contract, arguments, resources, fontResolver);
    }

    /**
     * Задаёт, куда граф пишет строки ноды {@code Debug.Print}, в том числе из вложенных компонентов.
     *
     * @param value получатель строк; {@code null} — лог игры
     * @return новые настройки
     */
    public LoadOptions print(Consumer<String> value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, value, contract, arguments, resources, fontResolver);
    }

    /**
     * Задаёт контракт мода: экран, корень которого — виджет с контрактом, получает его члены. {@code UiPacks}
     * подставляет контракт сам, если экран зарегистрирован в {@code UiMods}.
     *
     * @param value контракт или {@code null}
     * @return новые настройки
     */
    public LoadOptions contract(dev.sixik.unigui.xaml.component.UiContract value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, print, value, arguments, resources, fontResolver);
    }

    /**
     * Задаёт значения параметров и переменных экрана, корень которого — виджет с контрактом. Они применяются до
     * события {@code Construct}, поэтому граф уже при построении видит данные.
     *
     * @param value значения по именам или {@code null}
     * @return новые настройки
     */
    public LoadOptions arguments(dev.sixik.unigui.xaml.component.Args value) {
        return new LoadOptions(strictAttributes, maxDepth, textureResolver, commands, bindingContext, extensions, nodeObserver, print, contract, value, resources, fontResolver);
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
