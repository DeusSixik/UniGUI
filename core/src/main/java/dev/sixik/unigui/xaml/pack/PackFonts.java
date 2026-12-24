package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.impl.text.DefaultFontRegistry;

import java.io.IOException;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

/** Шрифты одного пака или проекта. Файл декодируется при первом обращении и после замены его байтов. */
public final class PackFonts {
    public static final String FOLDER = "fonts/";
    private final Function<String, byte[]> files;
    private final Map<String, Cached> loaded = new HashMap<>();

    private record Cached(byte[] source, FontFace face) {}

    /** Источник возвращает неизменяемые байты по пути внутри пака или null. */
    public PackFonts(Function<String, byte[]> files) {
        this.files = files;
    }

    /** Поддерживаемые форматы файлов в каталоге шрифтов. */
    public static boolean supported(String name) {
        String lower = name.toLowerCase(Locale.ROOT);
        return lower.endsWith(".ttf") || lower.endsWith(".otf");
    }

    /** Принимает путь относительно fonts/ с необязательным пространством имён пака. */
    public synchronized FontFace find(String namespace, String id) {
        String name = id.startsWith(namespace + ":") ? id.substring(namespace.length() + 1) : id;
        if (name.contains(":") || !supported(name)) return null;
        String path = name.startsWith(FOLDER) ? name : FOLDER + name;
        byte[] bytes = files.apply(path);
        if (bytes == null) {
            loaded.remove(id);
            return null;
        }
        Cached cached = loaded.get(id);
        if (cached != null && cached.source == bytes) return cached.face;
        try {
            FontFace face = new DefaultFontRegistry().register(id, bytes);
            loaded.put(id, new Cached(bytes, face));
            return face;
        } catch (IOException invalid) {
            throw new IllegalArgumentException("Invalid font '" + path + "'", invalid);
        }
    }
}
