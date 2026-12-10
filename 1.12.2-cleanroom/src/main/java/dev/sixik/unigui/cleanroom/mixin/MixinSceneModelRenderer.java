package dev.sixik.unigui.cleanroom.mixin;

import dev.sixik.unigui.cleanroom.backend.CleanroomSceneCapture;
import net.minecraft.client.model.ModelBox;
import net.minecraft.client.model.ModelRenderer;
import net.minecraft.client.renderer.GlStateManager;
import net.minecraft.client.renderer.Tessellator;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Streams boxes under their animated matrix instead of replaying an opaque GL display list.
 */
@Mixin(ModelRenderer.class)
public abstract class MixinSceneModelRenderer {
    /**
     * Skips recording a display list while its underlying quads are captured. The part stays uncompiled, so its next
     * normal render records the list.
     *
     * <p>Not a {@code @Shadow} plus {@code @Redirect}: the build does not rename shadowed members to SRG, so a shadow
     * of a vanilla member works in dev and crashes the released jar.</p>
     *
     * @param scale model units per block
     * @param ci    display-list compilation
     */
    @Inject(method = "compileDisplayList(F)V", at = @At("HEAD"), cancellable = true, require = 1)
    private void unigui$compile(float scale, CallbackInfo ci) {
        if (CleanroomSceneCapture.active()) ci.cancel();
    }

    /**
     * @param list  native display-list name
     * @param scale original render method scale
     */
    @Redirect(method = {"render", "renderWithRotation"},
            at = @At(value = "INVOKE", target = "Lnet/minecraft/client/renderer/GlStateManager;callList(I)V"))
    private void unigui$drawBoxes(int list, float scale) {
        if (!CleanroomSceneCapture.active()) {
            GlStateManager.callList(list);
            return;
        }
        var buffer = Tessellator.getInstance().getBuffer();
        for (ModelBox box : ((ModelRenderer) (Object) this).cubeList) box.render(buffer, scale);
    }
}
