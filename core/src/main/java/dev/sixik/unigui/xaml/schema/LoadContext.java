package dev.sixik.unigui.xaml.schema;

import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.Fonts;
import dev.sixik.unigui.xaml.bind.XamlCommandRegistry;
import dev.sixik.unigui.xaml.load.XamlTextureResolver;

import java.util.function.Consumer;
import java.util.function.Function;

/**
 * Окружение загрузки: всё, что конвертерам и setter-ам нужно знать о внешнем мире.
 *
 * <p>В прежней реализации текстуры и команды передавались через {@code ThreadLocal}, из-за чего поведение
 * зависело от того, в каком потоке и внутри какого вызова загрузчика выполняется setter. Здесь контекст
 * явный параметр, поэтому схему можно использовать из любого потока.</p>
 *
 * <p>Классы {@link XamlTextureResolver} и {@link XamlCommandRegistry} пока взяты из прежнего API и будут
 * перенесены в пакет {@code xaml} на этапе удаления legacy.</p>
 */
public record LoadContext(XamlTextureResolver textures, XamlCommandRegistry commands, Consumer<String> print,
                          Function<String, FontFace> fontResolver) {
    /**
     * Контекст по умолчанию: простой резолвер текстур и пустой набор команд.
     */
    public static final LoadContext DEFAULT =
            new LoadContext(XamlTextureResolver.DEFAULT, XamlCommandRegistry.none());

    /**
     * Создаёт контекст.
     *
     * @param textures резолвер идентификаторов текстур; {@code null} заменяется простым
     * @param commands реестр именованных команд; {@code null} заменяется пустым
     */
    public LoadContext(XamlTextureResolver textures, XamlCommandRegistry commands) {
        this(textures, commands, null);
    }

    /**
     * Создаёт контекст со своим получателем строк ноды {@code Debug.Print}.
     *
     * @param textures резолвер идентификаторов текстур; {@code null} заменяется простым
     * @param commands реестр именованных команд; {@code null} заменяется пустым
     * @param print    получатель строк; {@code null} — лог игры
     */
    public LoadContext(XamlTextureResolver textures, XamlCommandRegistry commands, Consumer<String> print) {
        this(textures, commands, print, null);
    }

    public LoadContext {
        textures = textures == null ? XamlTextureResolver.DEFAULT : textures;
        commands = commands == null ? XamlCommandRegistry.none() : commands;
    }

    /** Ищет шрифт сначала в текущем паке, затем в реестре приложения. */
    public FontFace font(String id) {
        if (id == null || id.isBlank()) return null;
        String key = id.trim();
        FontFace face = fontResolver == null ? null : fontResolver.apply(key);
        if (face == null) face = Fonts.global().find(key);
        if (face == null) throw new IllegalArgumentException("Unknown font '" + key + "'");
        return face;
    }

    /**
     * Возвращает резолвер текстур.
     *
     * @return резолвер
     */
    @Override
    public XamlTextureResolver textures() {
        return textures;
    }

    /**
     * @return получатель строк ноды {@code Debug.Print} или {@code null}, если они идут в лог игры
     */
    @Override
    public Consumer<String> print() {
        return print;
    }

    /**
     * Возвращает реестр команд.
     *
     * @return реестр
     */
    @Override
    public XamlCommandRegistry commands() {
        return commands;
    }
}
