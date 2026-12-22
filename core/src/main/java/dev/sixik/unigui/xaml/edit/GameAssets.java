package dev.sixik.unigui.xaml.edit;

import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.widget.Widget;

import java.util.List;
import java.util.Objects;

/**
 * Ассеты запущенной игры для редактора: текстуры и шейдеры ресурспаков, предметы, блоки и сущности реестров.
 *
 * <p>Библиотека об игре не знает, поэтому реализацию ставит бэкенд один раз при старте клиента через
 * {@link #install(GameAssets)}. Без игры (тесты, снимки редактора) действует {@link #NONE}, и раздел Game Assets пуст.</p>
 *
 * <pre>{@code
 * GameAssets.install(new MinecraftGameAssets());
 * List<String> shaders = GameAssets.current().ids(GameAssets.Kind.SHADER); // unigui_testmod:shaders/retro_terminal.fsh
 * }</pre>
 */
public interface GameAssets {
    /**
     * Ничего нет: игра не запущена.
     */
    GameAssets NONE = kind -> List.of();

    /**
     * Ставит источник ассетов.
     *
     * @param assets источник; {@code null} возвращает {@link #NONE}
     */
    static void install(GameAssets assets) {
        Holder.current = Objects.requireNonNullElse(assets, NONE);
    }

    /**
     * @return источник, поставленный игрой, или {@link #NONE}
     */
    static GameAssets current() {
        return Holder.current;
    }

    /** Перевод из текущих ресурсов игры. При отсутствии перевода отображается сам ключ. */
    default String translate(String key) {
        return key;
    }

    /**
     * Отличает шейдеры интерфейса от остальных шейдеров игры: библиотека передаёт во фрагментный шейдер только
     * координату {@code uv}, поэтому остальные на ней просто не соберутся.
     *
     * @param source текст фрагментного шейдера
     * @return {@code true}, если шейдер можно поставить фоном
     */
    static boolean drawsInterface(String source) {
        // Эффекты экрана читают готовую картинку SourceTexture: у фона виджета её нет.
        return source != null && Holder.UV_INPUT.matcher(source).find() && !source.contains("SourceTexture");
    }

    /**
     * Все ассеты вида. Метод вызывается часто, поэтому долгий обход ресурсов реализация кэширует.
     *
     * @param kind вид
     * @return полные идентификаторы
     */
    List<String> ids(Kind kind);

    /**
     * Текстура с настоящими размерами картинки: по ним редактор показывает её без искажений и считает девять частей.
     *
     * @param id идентификатор из {@link #ids(Kind)}
     * @return описатель или {@code null}, если такой картинки нет
     */
    default TextureHandle texture(String id) {
        return null;
    }

    /**
     * Загружает картинку, которой нет в ресурсах игры: файл проекта.
     *
     * @param id      уникальное имя; повторный вызов с тем же именем заменяет картинку
     * @param png     содержимое файла PNG
     * @param options параметры текстуры
     * @return описатель или {@code null}, если бэкенд так не умеет
     */
    default TextureHandle load(String id, byte[] png, TextureOptions options) {
        return null;
    }

    /**
     * Живой предпросмотр предмета, блока или сущности.
     *
     * @param kind вид
     * @param id   идентификатор
     * @param size сторона квадрата в пикселях интерфейса
     * @return виджет или {@code null}, если показать нечем
     */
    default Widget preview(Kind kind, String id, float size) {
        return null;
    }

    /**
     * Вид ассета.
     */
    enum Kind {
        /**
         * Картинка: {@code minecraft:textures/block/stone.png}.
         */
        TEXTURE,
        /**
         * Фрагментный шейдер, который рисует прямоугольник интерфейса.
         */
        SHADER,
        /**
         * Предмет реестра: {@code minecraft:diamond}.
         */
        ITEM,
        /**
         * Блок реестра: {@code minecraft:stone}.
         */
        BLOCK,
        /**
         * Сущность реестра: {@code minecraft:zombie}.
         */
        ENTITY
    }

    /**
     * Хранилище поставленного источника.
     */
    final class Holder {
        private static final java.util.regex.Pattern UV_INPUT =
                java.util.regex.Pattern.compile("\\b(in|varying)\\s+(\\w+\\s+)?vec2\\s+uv\\s*;");
        private static volatile GameAssets current = NONE;

        private Holder() {
        }
    }
}
