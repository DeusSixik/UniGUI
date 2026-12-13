package dev.sixik.unigui.widgets.minecraft;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.render.RenderContext;
import dev.sixik.unigui.api.render.TextureHandle;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftClientCompat;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftGuiRenderBackend;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ItemLike;

public final class MinecraftItemPreviewWidget extends MinecraftPreviewWidget {
    private ItemStack stack = ItemStack.EMPTY;
    /**
     * Предмет, стек которого ещё не создан: в 26.x до загрузки мира {@code ItemStack} создать нельзя (так бывает в
     * редакторе, открытом из главного меню). Стек создаётся при первом обращении, когда это станет можно.
     */
    private ItemLike pending;
    private boolean decorations = true;

    public MinecraftItemPreviewWidget(String label, ItemLike item) {
        super(label);
        item(item);
    }

    public MinecraftItemPreviewWidget(String label, ItemStack stack) {
        super(label);
        stack(stack);
    }

    public ItemStack stack() {
        if (pending != null && MinecraftClientCompat.itemsReady()) {
            stack = new ItemStack(pending);
            pending = null;
        }
        return stack;
    }

    public MinecraftItemPreviewWidget stack(ItemStack stack) {
        this.stack = stack == null ? ItemStack.EMPTY : stack.copy();
        pending = null;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    /**
     * Показывает один предмет. Стек создаётся сразу, если это уже можно, иначе при первом рисовании после загрузки мира.
     *
     * @param item предмет; {@code null} — пусто
     * @return этот виджет
     */
    public MinecraftItemPreviewWidget item(ItemLike item) {
        stack = ItemStack.EMPTY;
        pending = item;
        stack();
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    protected boolean previewReady() {
        return !stack().isEmpty();
    }

    public boolean decorations() {
        return decorations;
    }

    public MinecraftItemTooltip vanillaTooltip() {
        return new MinecraftItemTooltip(this, this::stack);
    }

    public MinecraftItemPreviewWidget addVanillaTooltip(OverlayLayer overlayLayer) {
        if (overlayLayer != null) {
            overlayLayer.addOverlay(vanillaTooltip());
        }
        return this;
    }

    public MinecraftItemPreviewWidget decorations(boolean decorations) {
        if (this.decorations == decorations) return this;
        this.decorations = decorations;
        invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    @Override
    protected void renderMinecraftPreview(MinecraftGuiRenderBackend backend, float x, float y, float size, float opacity) {
        backend.renderItemPreview(stack(), x, y, size, opacity, decorations);
    }

    @Override
    protected TextureHandle previewTexture(RenderContext context, float size) {
        ItemStack stack = stack();
        if (decorations || stack.isEmpty()) return null;
        if (context.backend() instanceof MinecraftGuiRenderBackend backend) {
            return backend.cachedItemPreviewTexture(stack, size);
        }
        return null;
    }

    @Override
    protected String fallbackText() {
        return "item";
    }
}
