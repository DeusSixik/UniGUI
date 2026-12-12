package dev.sixik.unigui.xaml.project;

import dev.sixik.unigui.xaml.pack.AssetPack;
import dev.sixik.unigui.xaml.pack.AssetPackWriter;
import dev.sixik.unigui.xaml.pack.PackManifest;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

/**
 * Резервная копия несохранённых правок проекта. Файлы самого проекта автосохранение не трогает: копия лежит рядом с его
 * папкой в {@code <папка>.autosave.zip}, пишется вскоре после правки и исчезает, когда сохранять больше нечего.
 *
 * <p>Если редактор закрыли или игра упала с несохранёнными правками, при следующем открытии {@link #recovery()}
 * вернёт копию. Пока на вопрос не ответили ({@link #restore()} или {@link #discard()}), новые копии не пишутся, чтобы
 * не затереть старую.</p>
 *
 * <p>Все методы вызываются из потока редактора; архив собирается и пишется в фоне.</p>
 */
public final class ProjectAutosave {
    /**
     * Копия пишется, когда правок не было столько секунд.
     */
    public static final float QUIET_SECONDS = 2.0f;
    /**
     * При непрерывной правке копия пишется не реже, чем раз в столько секунд.
     */
    public static final float MAX_SECONDS = 15.0f;
    private static final float CHECK_SECONDS = 0.5f;

    /**
     * Найденная копия.
     *
     * @param time  когда записана
     * @param files файлы, которые в ней отличаются от проекта
     */
    public record Recovery(Instant time, List<String> files) {
        public Recovery {
            files = List.copyOf(files);
        }
    }

    /**
     * Содержимое проекта в один момент. Тексты и массивы не меняются на месте, поэтому снимок можно читать из другого
     * потока, а «ничего не изменилось» узнаётся сравнением ссылок.
     */
    private record Content(PackManifest manifest, Map<String, Object> files, boolean unsaved) {
        static Content of(Project project) {
            return new Content(project.manifest(), project.liveFiles(), project.unsaved());
        }

        boolean untouched(Content other) {
            if (other == null || unsaved != other.unsaved || files.size() != other.files.size()
                    || !manifest.equals(other.manifest)) return false;
            for (Map.Entry<String, Object> file : files.entrySet()) {
                if (file.getValue() != other.files.get(file.getKey())) return false;
            }
            return true;
        }

        boolean sameAs(Content other) {
            return manifest.equals(other.manifest) && differences(other).isEmpty();
        }

        List<String> differences(Content other) {
            TreeSet<String> names = new TreeSet<>(files.keySet());
            names.addAll(other.files.keySet());
            names.removeIf(name -> same(files.get(name), other.files.get(name)));
            return List.copyOf(names);
        }

        private static boolean same(Object a, Object b) {
            if (a == b) return true;
            if (a == null || b == null) return false;
            return a instanceof String && b instanceof String ? a.equals(b) : Arrays.equals(bytes(a), bytes(b));
        }

        private static byte[] bytes(Object value) {
            return value instanceof String text ? text.getBytes(StandardCharsets.UTF_8) : (byte[]) value;
        }

        byte[] archive() {
            AssetPackWriter writer = new AssetPackWriter(manifest);
            files.forEach((name, value) -> writer.add(name, bytes(value)));
            return writer.toBytes();
        }
    }

    private final Project project;
    private final Path file;
    private AssetPack found;
    private Recovery recovery;
    /**
     * Содержимое, которое незачем беречь: то, с чем проект открыли, или сохранённое.
     */
    private Content clean;
    private Content seen;
    private boolean waiting;
    private float sinceCheck;
    private float sinceEdit;
    private float sinceFirstEdit;
    /**
     * Записи идут по одной в порядке вызова.
     */
    private CompletableFuture<Void> writing = CompletableFuture.completedFuture(null);
    private volatile Instant written;
    private volatile String failure = "";

    /**
     * @param project проект в том виде, в каком его только что открыли
     * @param folder  папка, в которую он сохраняется
     */
    public ProjectAutosave(Project project, Path folder) {
        this.project = project;
        this.file = fileFor(folder);
        this.clean = Content.of(project);
        this.seen = clean;
        find();
    }

    /**
     * @param folder папка проекта
     * @return файл его резервной копии
     */
    public static Path fileFor(Path folder) {
        Path absolute = folder.toAbsolutePath();
        return absolute.resolveSibling(absolute.getFileName() + ".autosave.zip");
    }

    private void find() {
        if (!Files.isRegularFile(file)) return;
        try {
            AssetPack pack = AssetPack.open(file);
            Map<String, Object> files = new java.util.TreeMap<>();
            for (String name : pack.names()) {
                if (!name.equals(PackManifest.FILE)) files.put(name, pack.bytes(name).orElseThrow());
            }
            Content copy = new Content(pack.manifest(), files, true);
            if (copy.sameAs(clean)) {
                delete(); // сохранить успели, убрать копию — нет
                return;
            }
            found = pack;
            recovery = new Recovery(Files.getLastModifiedTime(file).toInstant(), copy.differences(clean));
        } catch (IOException | RuntimeException broken) {
            failure = "Cannot read the backup: " + broken.getMessage();
        }
    }

    /**
     * @return копия прошлого сеанса, о которой ещё не решили
     */
    public Optional<Recovery> recovery() {
        return Optional.ofNullable(recovery);
    }

    /**
     * Возвращает в проект правки из копии. На диске ничего не меняется: документы остаются несохранёнными, а
     * {@link Project#undo()} возвращает проект к виду до восстановления.
     */
    public void restore() {
        if (found == null) return;
        AssetPack pack = found;
        found = null;
        recovery = null;
        project.restore(pack, "Restore Unsaved Changes");
    }

    /**
     * Отказывается от копии и удаляет её.
     */
    public void discard() {
        if (found == null) return;
        found = null;
        recovery = null;
        delete();
    }

    /**
     * Следит за правками; вызывается каждый кадр.
     *
     * @param seconds время с прошлого вызова
     */
    public void tick(float seconds) {
        if (recovery != null) return;
        if (waiting) {
            sinceEdit += seconds;
            sinceFirstEdit += seconds;
        }
        sinceCheck += seconds;
        if (sinceCheck < CHECK_SECONDS) return;
        sinceCheck = 0.0f;
        look();
        if (waiting && (!seen.unsaved() || sinceEdit >= QUIET_SECONDS || sinceFirstEdit >= MAX_SECONDS)) write();
    }

    private void look() {
        Content now = Content.of(project);
        if (now.untouched(seen)) return;
        seen = now;
        sinceEdit = 0.0f;
        if (!waiting) sinceFirstEdit = 0.0f;
        waiting = true;
    }

    /**
     * Пишет копию сейчас и ждёт конца записи; вызывается при закрытии редактора.
     */
    public void flush() {
        if (recovery == null) {
            look();
            if (waiting) write();
        }
        writing.join();
    }

    private void write() {
        waiting = false;
        Content content = seen;
        if (!content.unsaved()) clean = content;
        if (content.sameAs(clean)) {
            delete();
            return;
        }
        enqueue(() -> {
            SafeFiles.write(file, content.archive());
            written = Instant.now();
        }, "Autosave failed: ");
    }

    private void delete() {
        enqueue(() -> {
            Files.deleteIfExists(file);
            written = null;
        }, "Cannot delete the backup: ");
    }

    private interface Job {
        void run() throws IOException;
    }

    private void enqueue(Job job, String problem) {
        writing = writing.thenRunAsync(() -> {
            try {
                job.run();
                failure = "";
            } catch (IOException | RuntimeException error) {
                failure = problem + error.getMessage();
            }
        });
    }

    /**
     * @return когда записана копия, в которой есть несохранённые правки, или пусто
     */
    public Optional<Instant> written() {
        return Optional.ofNullable(written);
    }

    /**
     * @return почему последняя запись не удалась; пусто, если всё в порядке
     */
    public String failure() {
        return failure;
    }
}
