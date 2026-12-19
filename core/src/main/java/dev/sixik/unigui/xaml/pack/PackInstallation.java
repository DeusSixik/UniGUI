package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.render.shaders.ShaderProviders;
import dev.sixik.unigui.xaml.UiDocument;
import dev.sixik.unigui.xaml.component.ComponentDefinition;
import dev.sixik.unigui.xaml.component.Components;
import dev.sixik.unigui.xaml.component.WidgetRoot;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.struct.StructType;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Результат установки пака: что зарегистрировано и что не удалось.
 *
 * <p>Установка не обрывается на первой ошибке: исправные файлы ставятся, а для остальных в {@link #problems()}
 * записано, какой файл и почему. {@link #close()} снимает всё, что поставила установка, — пак можно выгрузить или
 * заменить новой версией без перезапуска.</p>
 */
public final class PackInstallation implements AutoCloseable {
    private final AssetPack pack;
    private final List<String> structs = new ArrayList<>();
    private final Set<String> components = new LinkedHashSet<>();
    private final List<String> problems = new ArrayList<>();
    private final Map<String, String> invalidComponents = new LinkedHashMap<>();
    private volatile List<PendingComponent> pending = List.of();
    private PackShaders shaders;
    private volatile boolean closed;

    private record PendingComponent(String path, String id, String tag, UiDocument document, String problem) {
        PendingComponent failed(RuntimeException failure) {
            return new PendingComponent(path, id, tag, document, path + ": " + failure.getMessage());
        }
    }

    private PackInstallation(AssetPack pack) {
        this.pack = pack;
    }

    static PackInstallation install(AssetPack pack) {
        PackInstallation installation = new PackInstallation(pack);
        installation.installStructs();
        installation.installComponents(null);
        installation.installShaders();
        UiPacks.added(installation);
        return installation;
    }

    /**
     * Структуры ссылаются друг на друга, поэтому ставятся проходами, пока что-то ещё удаётся поставить.
     */
    private void installStructs() {
        List<String> pending = new ArrayList<>(pack.names("structs/"));
        pending.removeIf(name -> !AssetPack.isDocument(name));
        List<String> failures = new ArrayList<>();
        boolean progress = true;
        while (progress && !pending.isEmpty()) {
            progress = false;
            failures.clear();
            for (java.util.Iterator<String> it = pending.iterator(); it.hasNext(); ) {
                String path = it.next();
                try {
                    StructType type = StructType.parse(pack.documentText(path).orElseThrow());
                    Structs.register(type);
                    structs.add(type.name());
                    it.remove();
                    progress = true;
                } catch (RuntimeException failure) {
                    failures.add(path + ": " + failure.getMessage());
                }
            }
        }
        problems.addAll(failures);
    }

    /**
     * Шейдеры пака отдаются рендеру, пока пак стоит.
     */
    private void installShaders() {
        if (pack.names(PackShaders.FOLDER).isEmpty()) return;
        // Файлы шейдеров читаются через слои: шейдер из пака игрока закрывает шейдер мода с тем же именем.
        shaders = new PackShaders(pack.namespace(), path -> UiPacks.pack(pack.namespace())
                .map(visible -> visible.files().get(path)).orElseGet(() -> pack.files().get(path)));
        ShaderProviders.register(shaders);
    }

    private void installComponents(List<String> restore) {
        List<PendingComponent> failed = new ArrayList<>(pending);
        for (String path : pack.names("components/")) {
            if (!AssetPack.isDocument(path)) continue;
            String file = path.substring("components/".length(), path.lastIndexOf('.'));
            String id = pack.manifest().id() + "/" + file;
            if (restore != null && !restore.contains(id)) continue;
            UiDocument document;
            try {
                document = XamlFormat.INSTANCE.read(pack.documentText(path).orElseThrow());
            } catch (RuntimeException failure) {
                // Повторная регистрация типов не исправит синтаксис файла.
                if (restore == null) invalidComponents.put(id, path + ": " + failure.getMessage());
                continue;
            }
            if (restore != null) failed.removeIf(entry -> entry.path().equals(path));
            try {
                Components.register(ComponentDefinition.parse(id, document));
                components.add(id);
            } catch (RuntimeException failure) {
                if (restore != null) components.remove(id);
                String tag = WidgetRoot.name(document.root()).map(name -> name.local()).orElse("");
                String problem = path + ": " + failure.getMessage();
                if (!tag.isEmpty()) {
                    failed.add(new PendingComponent(path, id, tag, document, problem));
                } else if (restore == null) {
                    // Без корня Component с именем файл нельзя зарегистрировать при любом составе типов.
                    invalidComponents.put(id, problem);
                }
            }
        }
        pending = List.copyOf(failed);
    }

    boolean hasPending() {
        return !closed && !pending.isEmpty();
    }

    Optional<String> componentProblem(String name) {
        if (!closed) {
            for (PendingComponent entry : pending) {
                if (entry.id().equals(name) || entry.tag().equals(name)) return Optional.of(entry.problem());
            }
            return Optional.ofNullable(invalidComponents.get(name));
        }
        return Optional.empty();
    }

    /**
     * Повторяет регистрацию компонентов после появления типов мода. Уже занятые идентификаторы
     * пропускаются. Успешно зарегистрированные компоненты принадлежат этой установке до {@link #close()}.
     *
     * @return число компонентов, зарегистрированных при этом вызове
     */
    public synchronized int retryPending() {
        if (!hasPending()) return 0;
        List<PendingComponent> remaining = new ArrayList<>();
        int added = 0;
        for (PendingComponent entry : pending) {
            try {
                // Проверка и регистрация используют тот же монитор, что и реестр компонентов.
                synchronized (Components.class) {
                    if (Components.find(entry.id()).isPresent()) {
                        remaining.add(entry);
                        continue;
                    }
                    Components.register(ComponentDefinition.parse(entry.id(), entry.document()));
                }
                components.add(entry.id());
                added++;
            } catch (RuntimeException failure) {
                remaining.add(entry.failed(failure));
            }
        }
        pending = List.copyOf(remaining);
        return added;
    }

    /**
     * @return пак, который установлен
     */
    public AssetPack pack() {
        return pack;
    }

    /**
     * @return {@code true}, если установка уже снята
     */
    public boolean closed() {
        return closed;
    }

    /**
     * @return имена установленных структур
     */
    public synchronized List<String> structs() {
        return List.copyOf(structs);
    }

    /**
     * @return идентификаторы установленных компонентов ({@code packId/файл})
     */
    public synchronized List<String> components() {
        return List.copyOf(components);
    }

    /**
     * @return проблемы: файл и причина; пусто, если всё поставилось
     */
    public List<String> problems() {
        List<String> result = new ArrayList<>(problems);
        result.addAll(invalidComponents.values());
        for (PendingComponent entry : pending) result.add(entry.problem());
        return List.copyOf(result);
    }

    /**
     * @return {@code true}, если проблем нет
     */
    public boolean clean() {
        return problems.isEmpty() && invalidComponents.isEmpty() && pending.isEmpty();
    }

    /**
     * Требует чистой установки.
     *
     * @return эта установка
     * @throws IllegalStateException если были проблемы; сообщение перечисляет их все
     */
    public PackInstallation requireClean() {
        if (!clean()) {
            List<String> failures = problems();
            close();
            throw new IllegalStateException("Pack " + pack.manifest().id() + " did not install cleanly:\n  "
                    + String.join("\n  ", failures));
        }
        return this;
    }

    /**
     * Снимает регистрацию установленных компонентов и структур.
     */
    @Override
    public void close() {
        List<String> removedComponents;
        List<String> removedStructs;
        synchronized (this) {
            if (closed) return;
            closed = true;
            removedComponents = List.copyOf(components);
            removedStructs = List.copyOf(structs);
            components.clear();
            structs.clear();
        }
        if (shaders != null) ShaderProviders.unregister(shaders);
        for (String id : removedComponents) Components.unregister(id);
        for (String name : removedStructs) Structs.unregister(name);
        UiPacks.removed(this, removedComponents, removedStructs);
    }

    /**
     * Снова ставит свои виджеты и структуры из списков: их сняла установка другого слоя того же пространства имён.
     */
    synchronized void reinstate(List<String> componentIds, List<String> structNames) {
        if (closed) return;
        for (String path : pack.names("structs/")) {
            if (!AssetPack.isDocument(path)) continue;
            try {
                StructType type = StructType.parse(pack.documentText(path).orElseThrow());
                if (!structNames.contains(type.name())) continue;
                Structs.register(type);
                if (!structs.contains(type.name())) structs.add(type.name());
            } catch (RuntimeException ignored) {
                // при установке этот файл уже попал в problems
            }
        }
        if (!componentIds.isEmpty()) installComponents(componentIds);
    }
}
