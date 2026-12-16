package dev.sixik.unigui.xaml.pack;

import dev.sixik.unigui.api.render.shaders.ShaderProviders;
import dev.sixik.unigui.xaml.component.Components;
import dev.sixik.unigui.xaml.struct.StructType;
import dev.sixik.unigui.xaml.struct.Structs;

import java.util.ArrayList;
import java.util.List;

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
    private final List<String> components = new ArrayList<>();
    private final List<String> problems = new ArrayList<>();
    private PackShaders shaders;
    private boolean closed;

    private PackInstallation(AssetPack pack) {
        this.pack = pack;
    }

    static PackInstallation install(AssetPack pack) {
        PackInstallation installation = new PackInstallation(pack);
        installation.installStructs();
        installation.installComponents();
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

    private void installComponents() {
        for (String path : pack.names("components/")) {
            if (!AssetPack.isDocument(path)) continue;
            String file = path.substring("components/".length(), path.length() - AssetPack.XAML.length());
            String id = pack.manifest().id() + "/" + file;
            try {
                Components.register(id, pack.documentText(path).orElseThrow());
                components.add(id);
            } catch (RuntimeException failure) {
                problems.add(path + ": " + failure.getMessage());
            }
        }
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
    public List<String> structs() {
        return List.copyOf(structs);
    }

    /**
     * @return идентификаторы установленных компонентов ({@code packId/файл})
     */
    public List<String> components() {
        return List.copyOf(components);
    }

    /**
     * @return проблемы: файл и причина; пусто, если всё поставилось
     */
    public List<String> problems() {
        return List.copyOf(problems);
    }

    /**
     * @return {@code true}, если проблем нет
     */
    public boolean clean() {
        return problems.isEmpty();
    }

    /**
     * Требует чистой установки.
     *
     * @return эта установка
     * @throws IllegalStateException если были проблемы; сообщение перечисляет их все
     */
    public PackInstallation requireClean() {
        if (!problems.isEmpty()) {
            close();
            throw new IllegalStateException("Pack " + pack.manifest().id() + " did not install cleanly:\n  "
                    + String.join("\n  ", problems));
        }
        return this;
    }

    /**
     * Снимает регистрацию установленных компонентов и структур.
     */
    @Override
    public void close() {
        if (closed) return;
        closed = true;
        if (shaders != null) ShaderProviders.unregister(shaders);
        List<String> removedComponents = List.copyOf(components);
        List<String> removedStructs = List.copyOf(structs);
        for (String id : components) Components.unregister(id);
        for (String name : structs) Structs.unregister(name);
        components.clear();
        structs.clear();
        UiPacks.removed(this, removedComponents, removedStructs);
    }

    /**
     * Снова ставит свои виджеты и структуры из списков: их сняла установка другого слоя того же пространства имён.
     */
    void reinstate(List<String> componentIds, List<String> structNames) {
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
        for (String path : pack.names("components/")) {
            if (!AssetPack.isDocument(path)) continue;
            String file = path.substring("components/".length(), path.lastIndexOf('.'));
            String id = pack.manifest().id() + "/" + file;
            if (!componentIds.contains(id)) continue;
            try {
                Components.register(id, pack.documentText(path).orElseThrow());
                if (!components.contains(id)) components.add(id);
            } catch (RuntimeException ignored) {
                // при установке этот файл уже попал в problems
            }
        }
    }
}
