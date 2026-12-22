package dev.sixik.unigui.gtnh.backend;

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
import net.minecraft.entity.EntityList;
import net.minecraft.entity.EntityLivingBase;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.util.ResourceLocation;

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
 * Game assets of the UI editor: textures and shaders found by {@link GtnhResourceListing}, items, blocks and living
 * entities of the registries.
 */
final class GtnhGameAssets implements GameAssets {
    @Override
    public String translate(String key) {
        return net.minecraft.client.resources.I18n.format(key, new Object[0]);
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
                if (shaders == null) shaders = GtnhResourceListing.shaders().stream()
                        .filter(GtnhGameAssets::drawsInterface).map(ResourceLocation::toString).toList();
                yield shaders;
            }
            default -> registries.computeIfAbsent(kind, GtnhGameAssets::registry);
        };
    }

    private void refresh() {
        int now = GtnhResourceReloads.generation();
        if (now == generation) return;
        generation = now;
        textures = GtnhResourceListing.textures().stream().map(ResourceLocation::toString).toList();
        shaders = null;
        sizes.clear();
    }

    private static List<String> registry(Kind kind) {
        return switch (kind) {
            case ITEM -> names(Item.itemRegistry.getKeys());
            case BLOCK -> names(Block.blockRegistry.getKeys());
            default -> {
                // Only living entities can be drawn; 1.7.10 knows them by plain names such as "Zombie".
                Set<String> names = new TreeSet<>();
                for (Object entry : EntityList.stringToClassMapping.entrySet()) {
                    Map.Entry<?, ?> entity = (Map.Entry<?, ?>) entry;
                    Class<?> type = (Class<?>) entity.getValue();
                    if (EntityLivingBase.class.isAssignableFrom(type) && !Modifier.isAbstract(type.getModifiers())) {
                        names.add(entity.getKey().toString());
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
        return size == null ? GtnhDynamicTextures.get(id) : new GtnhTextureHandle(location, size.width(), size.height());
    }

    @Override
    public TextureHandle load(String id, byte[] png, TextureOptions options) {
        try {
            BufferedImage image = ImageIO.read(new ByteArrayInputStream(png));
            return image == null ? null : GtnhDynamicTextures.replace(id, image, options);
        } catch (IOException | RuntimeException broken) {
            return null;
        }
    }

    @Override
    public Widget preview(Kind kind, String id, float size) {
        MinecraftPreviewWidget preview = switch (kind) {
            case ITEM -> {
                Item item = (Item) Item.itemRegistry.getObject(id);
                yield item == null ? null : MinecraftWidgets.itemPreview(null, new ItemStack(item));
            }
            case BLOCK -> {
                Block block = Block.getBlockFromName(id);
                yield block == null ? null : new MinecraftBlockPreviewWidget(null, block);
            }
            default -> MinecraftWidgets.entityPreview(null, id);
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
