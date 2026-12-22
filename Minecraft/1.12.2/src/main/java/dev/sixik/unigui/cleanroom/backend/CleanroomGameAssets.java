package dev.sixik.unigui.cleanroom.backend;

import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.api.render.TextureOptions;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.minecraft.MinecraftBlockPreviewWidget;
import dev.sixik.unigui.widgets.minecraft.MinecraftPreviewWidget;
import dev.sixik.unigui.widgets.minecraft.MinecraftWidgets;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.edit.ImageSize;
import net.minecraft.block.Block;
import net.minecraft.client.Minecraft;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;
import net.minecraftforge.fml.common.registry.EntityEntry;
import net.minecraftforge.fml.common.registry.ForgeRegistries;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

/**
 * Game assets of the UI editor: textures and shaders found by {@link CleanroomResourceListing}, items, blocks and living
 * entities of the registries.
 */
final class CleanroomGameAssets implements GameAssets {
    @Override
    public String translate(String key) {
        return net.minecraft.client.resources.I18n.format(key);
    }

    private final Map<Kind, List<String>> registries = new EnumMap<>(Kind.class);
    private final Map<String, ImageSize> sizes = new HashMap<>();
    private List<String> textures = List.of();
    private List<String> shaders;
    private int generation = -1;

    @Override
    public List<String> ids(Kind kind) {
        return switch (kind) {
            case TEXTURE -> {
                refresh();
                yield textures;
            }
            case SHADER -> {
                refresh();
                // Shaders of the game itself draw the world: only those with the UniGUI input are offered.
                if (shaders == null) shaders = CleanroomResourceListing.shaders().stream()
                        .filter(CleanroomGameAssets::drawsInterface).map(ResourceLocation::toString).toList();
                yield shaders;
            }
            default -> registries.computeIfAbsent(kind, CleanroomGameAssets::registry);
        };
    }

    private void refresh() {
        int now = CleanroomResourceReloads.generation();
        if (now == generation) return;
        generation = now;
        textures = CleanroomResourceListing.textures().stream().map(ResourceLocation::toString).toList();
        shaders = null;
        sizes.clear();
    }

    private static List<String> registry(Kind kind) {
        return switch (kind) {
            case ITEM -> names(ForgeRegistries.ITEMS.getKeys());
            case BLOCK -> names(ForgeRegistries.BLOCKS.getKeys());
            default -> {
                // Only living entities can be drawn.
                Set<String> names = new TreeSet<>();
                for (EntityEntry entry : ForgeRegistries.ENTITIES.getValuesCollection()) {
                    Class<?> type = entry.getEntityClass();
                    if (EntityLivingBase.class.isAssignableFrom(type) && !Modifier.isAbstract(type.getModifiers())) {
                        names.add(String.valueOf(entry.getRegistryName()));
                    }
                }
                yield List.copyOf(names);
            }
        };
    }

    private static List<String> names(Collection<?> keys) {
        Set<String> names = new TreeSet<>();
        for (Object key : keys) if (key != null && !"minecraft:air".equals(key.toString())) names.add(key.toString());
        return List.copyOf(names);
    }

    private static boolean drawsInterface(ResourceLocation location) {
        try (InputStream stream = open(location)) {
            return GameAssets.drawsInterface(new String(stream.readAllBytes(), StandardCharsets.UTF_8));
        } catch (IOException | RuntimeException unreadable) {
            return false;
        }
    }

    private static InputStream open(ResourceLocation location) throws IOException {
        return Minecraft.getMinecraft().getResourceManager().getResource(location).getInputStream();
    }

    @Override
    public TextureHandle texture(String id) {
        refresh();
        ResourceLocation location = new ResourceLocation(id);
        ImageSize size = sizes.computeIfAbsent(id, ignored -> {
            try (InputStream stream = open(location)) {
                return ImageSize.png(stream.readNBytes(ImageSize.HEADER)).orElse(null);
            } catch (IOException | RuntimeException missing) {
                return null;
            }
        });
        return size == null ? CleanroomDynamicTextures.get(id) : new CleanroomTextureHandle(location, size.width(), size.height());
    }

    @Override
    public TextureHandle load(String id, byte[] png, TextureOptions options) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
            return image == null ? null : CleanroomDynamicTextures.replace(id, image, options);
        } catch (IOException | RuntimeException broken) {
            return null;
        }
    }

    @Override
    public Widget preview(Kind kind, String id, float size) {
        MinecraftPreviewWidget preview = switch (kind) {
            case ITEM -> {
                Item item = ForgeRegistries.ITEMS.getValue(new ResourceLocation(id));
                yield item == null ? null : MinecraftWidgets.itemPreview(null, new ItemStack(item));
            }
            case BLOCK -> {
                Block block = ForgeRegistries.BLOCKS.getValue(new ResourceLocation(id));
                yield block == null ? null : new MinecraftBlockPreviewWidget(null, block);
            }
            default -> {
                EntityEntry entry = ForgeRegistries.ENTITIES.getValue(new ResourceLocation(id));
                yield entry == null ? null : MinecraftWidgets.entityPreview(null, entry);
            }
        };
        if (preview == null) return null;
        preview.labelVisible(false);
        preview.previewSize(size);
        preview.themeEnabled(false);
        // The default preview style turns the background and border on; a local style outranks it.
        preview.style(style -> style.put(StyleKeys.BACKGROUND_VISIBLE, false).put(StyleKeys.BORDER_VISIBLE, false));
        return preview;
    }
}
