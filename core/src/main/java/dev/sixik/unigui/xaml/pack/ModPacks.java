package dev.sixik.unigui.xaml.pack;

import java.io.IOException;
import java.net.URI;
import java.net.URL;
import java.nio.file.FileSystem;
import java.nio.file.FileSystems;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.*;
import java.util.stream.Stream;

/**
 * Паки, которые мод кладёт в свои ресурсы: папка {@code uipacks/} рядом с {@code assets/}.
 *
 * <pre>
 * src/main/resources/
 *     assets/mymod/...
 *     uipacks/
 *         shop/              пак распакованной папкой
 *             pack.xaml
 *             screens/main.xaml
 *             textures/icons/sword.png
 *         hud.zip            или готовым архивом
 * </pre>
 *
 * <p>Корни модов (jar или папку в среде разработки) даёт загрузчик; кроме того, папки {@code uipacks} находятся
 * через classpath ({@link #classpathRoots(ClassLoader...)}). Один и тот же мод, найденный двумя путями, читается
 * один раз.</p>
 */
public final class ModPacks {
    /**
     * Имя папки паков в ресурсах мода.
     */
    public static final String FOLDER = "uipacks";
    private static final String ZIP = ".zip";

    private ModPacks() {
    }

    /**
     * Найденный пак.
     *
     * @param pack   пак
     * @param source откуда: мод и путь внутри него
     */
    public record Found(AssetPack pack, String source) {
    }

    /**
     * Читает паки из папок {@code uipacks/} модов.
     *
     * @param roots    корни модов: jar-файл, папка ресурсов или корень файловой системы jar
     * @param problems сюда пишутся паки, которые не открылись
     * @return паки в порядке корней, внутри корня — по имени
     */
    public static List<Found> scan(Collection<Path> roots, List<String> problems) {
        List<Found> found = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (Path root : roots) {
            if (root == null || !seen.add(key(root))) continue;
            try {
                if (Files.isDirectory(root)) {
                    scanFolder(root.resolve(FOLDER), label(root), found, problems);
                } else if (Files.isRegularFile(root)) {
                    try (FileSystem jar = FileSystems.newFileSystem(root, (ClassLoader) null)) {
                        scanFolder(jar.getPath("/" + FOLDER), label(root), found, problems);
                    }
                }
            } catch (IOException | RuntimeException failure) {
                problems.add(label(root) + ": cannot read " + FOLDER + "/: " + failure.getMessage());
            }
        }
        return found;
    }

    private static void scanFolder(Path folder, String mod, List<Found> found, List<String> problems) throws IOException {
        if (!Files.isDirectory(folder)) return;
        List<Path> entries;
        try (Stream<Path> list = Files.list(folder)) {
            entries = list.sorted(Comparator.comparing(path -> path.getFileName().toString())).toList();
        }
        for (Path entry : entries) {
            String name = entry.getFileName().toString().replace("/", "");
            String source = mod + "/" + FOLDER + "/" + name;
            try {
                if (Files.isDirectory(entry) && Files.isRegularFile(entry.resolve(PackManifest.FILE))) {
                    found.add(new Found(AssetPack.openFolder(entry), source));
                } else if (Files.isRegularFile(entry) && name.toLowerCase(Locale.ROOT).endsWith(ZIP)) {
                    if (Files.size(entry) > AssetPack.MAX_TOTAL_BYTES) {
                        throw new IOException("the archive is larger than " + (AssetPack.MAX_TOTAL_BYTES >> 20) + " MB");
                    }
                    found.add(new Found(AssetPack.read(Files.readAllBytes(entry)), source));
                }
            } catch (IOException | RuntimeException failure) {
                problems.add(source + ": " + failure.getMessage());
            }
        }
    }

    /**
     * Корни, в которых classpath видит папку {@code uipacks}: папки ресурсов в среде разработки и jar-файлы модов.
     *
     * @param loaders загрузчики классов; {@code null} пропускаются
     * @return корни без повторов
     */
    public static List<Path> classpathRoots(ClassLoader... loaders) {
        Map<String, Path> roots = new LinkedHashMap<>();
        for (ClassLoader loader : loaders) {
            if (loader == null) continue;
            Enumeration<URL> urls;
            try {
                urls = loader.getResources(FOLDER);
            } catch (IOException failure) {
                continue;
            }
            while (urls.hasMoreElements()) {
                Path root = rootOf(urls.nextElement());
                if (root != null) roots.putIfAbsent(key(root), root);
            }
        }
        return List.copyOf(roots.values());
    }

    /**
     * Корень мода по адресу его папки {@code uipacks}; {@code null}, если адрес не понять.
     */
    private static Path rootOf(URL url) {
        try {
            String text = url.toString();
            if (text.startsWith("jar:")) {
                int bang = text.indexOf("!/");
                return bang < 0 ? null : Path.of(new URI(text.substring("jar:".length(), bang)));
            }
            Path folder = Path.of(url.toURI()); // file: и файловые системы загрузчиков модов
            return folder.getParent();
        } catch (Exception unreadable) {
            return null;
        }
    }

    /**
     * Один мод под разными путями (jar-файл и корень его файловой системы) даёт один ключ.
     */
    static String key(Path root) {
        try {
            String uri = root.toUri().toString();
            if (uri.startsWith("jar:")) {
                int bang = uri.indexOf("!/");
                return Path.of(new URI(bang < 0 ? uri.substring(4) : uri.substring(4, bang))).toAbsolutePath()
                        .normalize().toString();
            }
            if ("file".equals(root.toUri().getScheme())) return root.toAbsolutePath().normalize().toString();
            return uri;
        } catch (Exception odd) {
            return root.toString();
        }
    }

    private static String label(Path root) {
        Path name = root.getFileName();
        if (name != null) return name.toString();
        String key = key(root);
        int slash = Math.max(key.lastIndexOf('/'), key.lastIndexOf('\\'));
        return slash >= 0 ? key.substring(slash + 1) : key;
    }
}
