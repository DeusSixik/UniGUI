package dev.sixik.unigui.widgets.minecraft;

import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftClientCompat;
import dev.sixik.unigui.demo.ui.DemoAssets;
import dev.sixik.unigui.demo.ui.minecraft.DemoMinecraft;
import dev.sixik.unigui.demo.ui.minecraft.DemoMinecraftHost;
import dev.sixik.unigui.demo.ui.scene.SceneShowcase;
import dev.sixik.unigui.demo.ui.scene.SceneTutorialPlayer.Sequence;
import dev.sixik.unigui.tests.SceneFurnaceTutorial;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

import java.util.List;
import java.util.function.Consumer;

/**
 * Maps the version-neutral samples of the demo gallery to Minecraft 1.20+ items, blocks and entities.
 *
 * <p>The differences between 1.20.1 and 1.21.1 (potion and enchantment data) live in {@code MinecraftDemoCompat}.</p>
 */
public final class MinecraftDemoHost implements DemoMinecraftHost {
    private MinecraftDemoHost() {
    }

    /**
     * Makes the demo gallery show the Minecraft category and load its images. Safe to call more than once.
     */
    public static void install() {
        if (!(DemoMinecraft.host() instanceof MinecraftDemoHost)) DemoMinecraft.host(new MinecraftDemoHost());
        // Картинки галереи (раздел Textures и др.) из ресурсов demo; иначе остаются заглушки.
        DemoAssets.provider(MinecraftDemoAssets::load);
    }

    private static ItemStack stack(SampleItem item) {
        // В 26.x до загрузки мира компоненты предметов не привязаны и ItemStack создать нельзя.
        if (!MinecraftClientCompat.itemsReady()) return ItemStack.EMPTY;
        return switch (item) {
            case DIAMOND -> new ItemStack(Items.DIAMOND);
            case IRON_INGOT -> new ItemStack(Items.IRON_INGOT);
            case WORN_PICKAXE -> {
                ItemStack worn = new ItemStack(Items.DIAMOND_PICKAXE);
                worn.setDamageValue(900);
                yield worn;
            }
            case HEALING_POTION -> MinecraftDemoCompat.healingPotion();
            case BOW -> new ItemStack(Items.BOW);
            case EMERALD -> new ItemStack(Items.EMERALD);
            case ENCHANTED_SWORD -> MinecraftDemoCompat.enchantedSword();
            case CLOCK -> new ItemStack(Items.CLOCK);
            case COMPASS -> new ItemStack(Items.COMPASS);
            case CHEST -> new ItemStack(Blocks.CHEST);
        };
    }

    @Override
    public String platform() {
        return "Minecraft 1.20+";
    }

    @Override
    public Sequence furnaceTutorial() {
        return SceneFurnaceTutorial.create();
    }

    @Override
    public SceneShowcase.Blocks sceneBlocks() {
        return SceneShowcase.Blocks.MODERN;
    }

    /**
     * {@inheritDoc}
     */
    @Override
    public List<String> sceneElementIds(SceneElementKind kind) {
        return switch (kind) {
            case BLOCK -> BuiltInRegistries.BLOCK.stream().filter(block -> !block.defaultBlockState().isAir())
                    .map(block -> BuiltInRegistries.BLOCK.getKey(block).toString()).toList();
            case ITEM -> BuiltInRegistries.ITEM.stream().filter(item -> item != Items.AIR)
                    .map(item -> BuiltInRegistries.ITEM.getKey(item).toString()).toList();
            case ENTITY -> BuiltInRegistries.ENTITY_TYPE.stream().filter(EntityType::canSummon)
                    .map(type -> BuiltInRegistries.ENTITY_TYPE.getKey(type).toString()).toList();
        };
    }

    @Override
    public Widget item(String label, SampleItem item, int count, boolean decorations, float opacity,
                       float size, Consumer<Widget> overlays) {
        ItemStack stack = stack(item);
        stack.setCount(Math.max(1, count));
        MinecraftItemPreviewWidget preview = MinecraftWidgets.itemPreview(label, stack);
        preview.previewSize(size);
        preview.decorations(decorations);
        if (overlays != null) {
            MinecraftItemTooltip tooltip = preview.vanillaTooltip();
            // Like the vanilla inventory: the box follows the mouse (12 right, 12 up) instead of sitting under the icon.
            tooltip.followPointer(true);
            tooltip.offset(12.0f, -12.0f);
            overlays.accept(tooltip);
        }
        if (opacity < 1.0f) preview.opacity(opacity);
        return preview;
    }

    @Override
    public Widget block(String label, SampleBlock block, float size) {
        Block mapped = switch (block) {
            case GRASS -> Blocks.GRASS_BLOCK;
            case RED_WOOL -> MinecraftClientCompat.redWool();
            case GLASS -> Blocks.GLASS;
            case LOG -> Blocks.OAK_LOG;
        };
        MinecraftBlockPreviewWidget preview = new MinecraftBlockPreviewWidget(label, mapped);
        preview.previewSize(size);
        return preview;
    }

    @Override
    public Widget entity(String label, SampleEntity entity, float size) {
        // The player cannot be created from its EntityType, so the preview would only show a head placeholder.
        EntityType<? extends net.minecraft.world.entity.LivingEntity> type = switch (entity) {
            case ZOMBIE -> MinecraftClientCompat.ZOMBIE;
            case PIG -> MinecraftClientCompat.PIG;
            case CREEPER -> MinecraftClientCompat.CREEPER;
            case CHICKEN -> MinecraftClientCompat.CHICKEN;
            case PLAYER -> null;
        };
        if (type == null) return null;
        MinecraftEntityPreviewWidget preview = new MinecraftEntityPreviewWidget(label, type);
        preview.previewSize(size);
        return preview;
    }

    @Override
    public Widget itemPicker(OverlayLayer overlay) {
        return MinecraftWidgets.itemPicker().overlayLayer(overlay);
    }

    @Override
    public Widget texturePicker(OverlayLayer overlay) {
        return MinecraftWidgets.texturePicker().overlayLayer(overlay);
    }
}
