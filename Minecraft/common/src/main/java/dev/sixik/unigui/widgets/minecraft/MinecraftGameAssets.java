package dev.sixik.unigui.widgets.minecraft;

import com.mojang.blaze3d.platform.NativeImage;
import dev.sixik.unigui.api.render.SimpleTextureHandle;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftClientCompat;
import dev.sixik.unigui.backend.minecraft_impl.UniGuiTextures;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.edit.ImageSize;
import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.DefaultAttributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Ассеты игры для редактора интерфейса на Minecraft 1.20+ и 26.x: текстуры и шейдеры включённых ресурспаков, предметы,
 * блоки и живые сущности реестров.
 */
public final class MinecraftGameAssets implements GameAssets {
    @Override
    public String translate(String key) {
        return net.minecraft.network.chat.Component.translatable(key).getString();
    }

    /** Наборы ресурсов, по которым собран список: после перезагрузки ресурсов это другие объекты. */
    private List<?> packs = List.of();
    private Map<String, Resource> textures = Map.of();
    private List<String> textureIds = List.of();
    private List<String> shaderIds;
    private final Map<String, ImageSize> sizes = new HashMap<>();
    private final Map<Kind, Map<String, Object>> registries = new HashMap<>();

    private MinecraftGameAssets() {
    }

    /** Делает ассеты игры доступными редактору. Повторный вызов безопасен. */
    public static void install() {
        if (!(GameAssets.current() instanceof MinecraftGameAssets)) GameAssets.install(new MinecraftGameAssets());
    }

    @Override
    public List<String> ids(Kind kind) {
        return switch (kind) {
            case TEXTURE -> {
                refresh();
                yield textureIds;
            }
            case SHADER -> {
                refresh();
                if (shaderIds == null) shaderIds = shaders();
                yield shaderIds;
            }
            default -> List.copyOf(registry(kind).keySet());
        };
    }

    private void refresh() {
        Minecraft minecraft = Minecraft.getInstance();
        if (minecraft == null) return;
        List<?> now = minecraft.getResourceManager().listPacks().toList();
        if (now.equals(packs)) return;
        packs = now;
        textures = list("textures", ".png");
        textureIds = List.copyOf(textures.keySet());
        shaderIds = null;
        sizes.clear();
    }

    private static Map<String, Resource> list(String folder, String extension) {
        Map<String, Resource> found = new TreeMap<>();
        for (var entry : Minecraft.getInstance().getResourceManager()
                .listResources(folder, id -> id.getPath().endsWith(extension)).entrySet()) {
            found.put(entry.getKey().toString(), entry.getValue());
        }
        return found;
    }

    /** Шейдеры самой игры рисуют мир и к интерфейсу не подходят, поэтому отбираются по исходнику. */
    private static List<String> shaders() {
        return list("shaders", ".fsh").entrySet().stream().filter(entry -> {
            try (InputStream stream = entry.getValue().open()) {
                return GameAssets.drawsInterface(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
            } catch (IOException | RuntimeException unreadable) {
                return false;
            }
        }).map(Map.Entry::getKey).toList();
    }

    private Map<String, Object> registry(Kind kind) {
        return registries.computeIfAbsent(kind, ignored -> {
            Map<String, Object> entries = new TreeMap<>();
            switch (kind) {
                case ITEM -> BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR)
                        .forEach(item -> entries.put(BuiltInRegistries.ITEM.getKey(item).toString(), item));
                case BLOCK -> BuiltInRegistries.BLOCK.stream().filter(block -> !block.defaultBlockState().isAir())
                        .forEach(block -> entries.put(BuiltInRegistries.BLOCK.getKey(block).toString(), block));
                // Показать можно только живую сущность: у стрел и лодок нет ни модели предпросмотра, ни атрибутов.
                default -> BuiltInRegistries.ENTITY_TYPE.stream().filter(EntityType::canSummon)
                        .filter(DefaultAttributes::hasSupplier)
                        .forEach(type -> entries.put(BuiltInRegistries.ENTITY_TYPE.getKey(type).toString(), type));
            }
            return entries;
        });
    }

    @Override
    public TextureHandle texture(String id) {
        refresh();
        Resource resource = textures.get(id);
        if (resource == null) return UniGuiTextures.get(id);
        ImageSize size = sizes.computeIfAbsent(id, ignored -> {
            try (InputStream stream = resource.open()) {
                return ImageSize.png(stream.readNBytes(ImageSize.HEADER)).orElse(null);
            } catch (IOException | RuntimeException unreadable) {
                return null;
            }
        });
        return size == null ? null : new SimpleTextureHandle(id, size.width(), size.height());
    }

    @Override
    public TextureHandle load(String id, byte[] png, TextureOptions options) {
        try {
            return UniGuiTextures.replace(id, NativeImage.read(new ByteArrayInputStream(png)), options);
        } catch (IOException | RuntimeException broken) {
            return null; // файл проекта не PNG: поле покажет значок
        }
    }

    @Override
    public Widget preview(Kind kind, String id, float size) {
        Object entry = registry(kind).get(id);
        if (entry == null) return null;
        MinecraftPreviewWidget preview;
        if (entry instanceof Item item) {
            // В 26.x до загрузки мира предмет создать нельзя: вместо картинки останется значок.
            if (!MinecraftClientCompat.itemsReady()) return null;
            preview = new MinecraftItemPreviewWidget(null, new ItemStack(item));
        } else if (entry instanceof Block block) {
            preview = new MinecraftBlockPreviewWidget(null, block);
        } else {
            preview = entity((EntityType<?>) entry);
        }
        preview.labelVisible(false);
        preview.previewSize(size);
        preview.themeEnabled(false);
        // Фон и рамку включает стандартный стиль предпросмотра; локальный стиль сильнее его.
        preview.style(style -> style.put(StyleKeys.BACKGROUND_VISIBLE, false).put(StyleKeys.BORDER_VISIBLE, false));
        return preview;
    }

    @SuppressWarnings("unchecked") // в списке только типы с атрибутами, а они есть лишь у живых
    private static MinecraftPreviewWidget entity(EntityType<?> type) {
        return new MinecraftEntityPreviewWidget(null, (EntityType<? extends LivingEntity>) type);
    }
}
