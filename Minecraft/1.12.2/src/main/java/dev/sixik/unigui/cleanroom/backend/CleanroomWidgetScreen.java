package dev.sixik.unigui.cleanroom.backend;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.debug.DebugFlags;
import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.debug.UiProfiler;
import dev.sixik.unigui.api.input.*;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.UiRenderPolicy;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.debug.DebugHotkeys;
import dev.sixik.unigui.impl.debug.DebugOverlayRenderer;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.widget.WidgetBase;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiScreen;
import net.minecraft.client.renderer.GlStateManager;
import org.lwjgl.input.Keyboard;
import org.lwjgl.input.Mouse;

import java.io.IOException;

/**
 * Native 1.12.2 screen that drives a backend-neutral UniGUI widget tree.
 */
final class CleanroomWidgetScreen extends GuiScreen implements CleanroomRenderHost {
    private final UniScreen source;
    private final Widget root;
    private final UIContext uiContext;
    /**
     * Native relative mouse input owned by this screen.
     */
    private final MouseCapture mouseCapture;
    private final InputHandle inputHandle;
    private final Runnable closeAction;
    private final String screenTitle;
    private final CleanroomPointer pointer = new CleanroomPointer();
    private final CleanroomWheel wheelTracker = new CleanroomWheel();
    private final DrawList drawList = new DrawList();
    /**
     * Commands for the on-screen profiler overlay, rendered after measuring the UI.
     */
    private final DrawList debugOverlayDrawList = new DrawList();
    /**
     * Reusable drawing context for profiler overlay commands.
     */
    private final DefaultRenderContext debugOverlayContext = new DefaultRenderContext(debugOverlayDrawList);
    private final DefaultRenderContext renderContext = new DefaultRenderContext(drawList);
    private final CleanroomGuiRenderBackend renderBackend;
    private final CleanroomRenderCache renderCache;
    private FontFace defaultFont;
    private KeyboardInputHandler keyboardInputHandler;
    private boolean layoutInitialized;
    private float lastLayoutWidth;
    private float lastLayoutHeight;
    private float lastLayoutScale;
    private boolean closed;
    private long frameIndex;
    private long lastFrameNanos;
    private float lastFrameTotalMillis;

    CleanroomWidgetScreen(UniScreen source, UIContext uiContext, Runnable closeAction) {
        this.source = source;
        this.root = source.root();
        this.uiContext = uiContext;
        this.inputHandle = new InputHandle(root, uiContext);
        this.mouseCapture = new MouseCapture(root, uiContext, new CleanroomMouseCaptureDevice());
        this.closeAction = closeAction;
        this.screenTitle = source.title();
        this.renderBackend = new CleanroomGuiRenderBackend(this);
        debugOverlayContext.backend(renderBackend);
        this.renderCache = new CleanroomRenderCache(renderBackend);
        this.renderContext.backend(renderBackend);
        attachContext(root);
    }

    private static void clearLayoutInvalidation(Widget widget) {
        widget.clearInvalidation(InvalidationFlags.LAYOUT);
        for (Widget child : widget.children()) clearLayoutInvalidation(child);
    }

    private static PointerButton pointerButton(int button) {
        return switch (button) {
            case 0 -> PointerButton.PRIMARY;
            case 1 -> PointerButton.SECONDARY;
            case 2 -> PointerButton.MIDDLE;
            case 3 -> PointerButton.BACK;
            case 4 -> PointerButton.FORWARD;
            default -> PointerButton.UNKNOWN;
        };
    }

    private static int currentModifiers() {
        int modifiers = 0;
        if (Keyboard.isKeyDown(Keyboard.KEY_LSHIFT) || Keyboard.isKeyDown(Keyboard.KEY_RSHIFT))
            modifiers |= KeyModifiers.SHIFT;
        if (Keyboard.isKeyDown(Keyboard.KEY_LCONTROL) || Keyboard.isKeyDown(Keyboard.KEY_RCONTROL))
            modifiers |= KeyModifiers.CONTROL;
        if (Keyboard.isKeyDown(Keyboard.KEY_LMENU) || Keyboard.isKeyDown(Keyboard.KEY_RMENU))
            modifiers |= KeyModifiers.ALT;
        return modifiers;
    }

    @Override
    public int logicalWidth() {
        return width;
    }

    @Override
    public int logicalHeight() {
        return height;
    }

    @Override
    public float opacity() {
        return 1.0f;
    }

    @Override
    public float uiScale() {
        return effectiveUiScale();
    }

    @Override
    public void initGui() {
        if (uiContext instanceof DefaultUIContext context) context.mouseCapture(mouseCapture);
        layoutInitialized = false;
        // Held keys repeat in text fields; the window default is off in 1.12.2.
        Keyboard.enableRepeatEvents(true);
    }

    @Override
    public boolean doesGuiPauseGame() {
        return source.pauseGame();
    }

    @Override
    public void drawScreen(int mouseX, int mouseY, float partialTicks) {
        drawDefaultBackground();
        super.drawScreen(mouseX, mouseY, partialTicks);
        uiContext.dispatcher().drain();

        float scale = effectiveUiScale();
        // Pointer motion is polled per frame; handleMouseInput only runs once per game tick (20 Hz).
        if (mouseCapture.active()) {
            Minecraft client = Minecraft.getMinecraft();
            mouseCapture.poll(width / (scale * Math.max(1, client.displayWidth)),
                    height / (scale * Math.max(1, client.displayHeight)));
        } else if (pointer.poll(this, width, height)) {
            inputHandle.pointerMoved(pointer.x() / scale, pointer.y() / scale, 0);
        }
        deliverWheel(scale);
        CleanroomHeldButtons.releaseLost(inputHandle);
        float logicalWidth = width / scale;
        float logicalHeight = height / scale;
        long now = System.nanoTime();
        float delta = lastFrameNanos == 0L ? 1.0f / 60.0f
                : Math.min(0.25f, (now - lastFrameNanos) / 1_000_000_000.0f);
        lastFrameNanos = now;
        uiContext.profiler().beginFrame(frameIndex);
        uiContext.debugCounters().beginFrame(frameIndex);
        boolean stats = CleanroomProfiling.beginFrame(uiContext);
        uiContext.debugCounters().recordFrameTotalMillis(lastFrameTotalMillis);
        try (ProfileScope ignored = uiContext.profiler().scope("animation")) {
            root.tick(new FrameContext(frameIndex, delta, partialTicks, FramePhase.ANIMATION));
        }
        boolean layoutChanged;
        try (ProfileScope ignored = uiContext.profiler().scope("layout")) {
            layoutChanged = updateLayout(logicalWidth, logicalHeight, scale);
        }
        // Offscreen widgets size their textures in physical pixels per UI unit.
        renderContext.pixelScale(pixelsPerUnitX());
        UiProfiler profiler = UiProfiler.active(uiContext);
        boolean profileOverlay = DebugFlags.has(uiContext.debugFlags(), DebugFlags.PROFILER_OVERLAY);
        renderBackend.profiler(profiler);
        try {
            drawList.clear();
            try (ProfileScope ignored = uiContext.profiler().scope("buildDrawList")) {
                UiRenderPolicy policy = source.renderPolicy();
                if (CleanroomRenderPolicies.usesCache(policy.mode())) {
                    renderCache.render(policy, root, renderContext, layoutChanged, logicalWidth, logicalHeight, now,
                            CleanroomProfiling.counters(uiContext, stats));
                } else {
                    renderCache.close();
                    root.render(renderContext);
                }
            }
            if (stats) CleanroomProfiling.recordDrawList(uiContext, drawList);

            GlStateManager.pushMatrix();
            GlStateManager.scale(scale, scale, 1.0f);
            try {
                if (!screenTitle.isEmpty()) drawCenteredString(fontRenderer, screenTitle, width / 2, 8, 0xFFFFFF);
                renderBackend.beginFrame(new FrameContext(frameIndex, 0.0f, partialTicks, FramePhase.RENDER));
                try (ProfileScope ignored = profiler.scope("renderBackend")) {
                    renderBackend.render(drawList, null);
                }
                renderBackend.profiler(UiProfiler.NOOP);
                uiContext.debugCounters().recordFrameCpuMillis((System.nanoTime() - now) / 1_000_000.0f);
                if (profileOverlay) {
                    debugOverlayDrawList.clear();
                    debugOverlayContext.pixelScale(renderContext.pixelScale());
                    DebugOverlayRenderer.render(debugOverlayContext, uiContext, logicalWidth, logicalHeight);
                    renderBackend.render(debugOverlayDrawList, null);
                }
            } finally {
                renderBackend.endFrame();
                GlStateManager.popMatrix();
            }
        } finally {
            renderBackend.profiler(UiProfiler.NOOP);
        }
        lastFrameTotalMillis = (System.nanoTime() - now) / 1_000_000.0f;
        uiContext.debugCounters().recordFrameTotalMillis(lastFrameTotalMillis);
        uiContext.keyboard().endFrame();
        CleanroomClientBootstrap.backend().renderScreen(this, mouseX, mouseY, partialTicks);
        // Resolved every frame, not only on movement: layout changes and drags move widgets under a still cursor.
        CleanroomClientBootstrap.backend().applyNativeScreenCursor(
                CleanroomMouseCursors.resolve(root, uiContext, pointer.x() / scale, pointer.y() / scale));
        frameIndex++;
    }

    /**
     * Hands the wheel that accumulated since the last frame to the UI; the same events are dropped on the tick.
     */
    private void deliverWheel(float scale) {
        int wheel = wheelTracker.poll();
        if (wheel == 0) return;
        if (mouseCapture.active()) {
            wheelTracker.markConsumed(wheel, System.nanoTime());
            return;
        }
        float notches = wheel / 120.0f;
        if (!CleanroomClientBootstrap.backend().screenMouseScrolled(this, pointer.x(), pointer.y(), notches)) {
            inputHandle.pointerScrolled(pointer.x() / scale, pointer.y() / scale, 0.0f, notches,
                    currentModifiers(), 0);
        }
        wheelTracker.markConsumed(wheel, System.nanoTime());
    }

    /**
     * @return {@code true} if layout ran
     */
    private boolean updateLayout(float logicalWidth, float logicalHeight, float scale) {
        // Смена масштаба меняет логический размер экрана (width / scale), но не ставит флаг LAYOUT у виджетов.
        // Без сравнения размера и масштаба корень остаётся разложенным под старый размер до initGui().
        if (layoutInitialized
                && Float.compare(logicalWidth, lastLayoutWidth) == 0
                && Float.compare(logicalHeight, lastLayoutHeight) == 0
                && Float.compare(scale, lastLayoutScale) == 0
                && !InvalidationFlags.has(root.subtreeInvalidationFlags(), InvalidationFlags.LAYOUT))
            return false;
        root.measure(new LayoutContext(logicalWidth, logicalHeight));
        root.arrange(new MutableRect(0.0f, 0.0f, logicalWidth, logicalHeight));
        clearLayoutInvalidation(root);
        layoutInitialized = true;
        lastLayoutWidth = logicalWidth;
        lastLayoutHeight = logicalHeight;
        lastLayoutScale = scale;
        return true;
    }

    @Override
    protected void mouseClicked(int mouseX, int mouseY, int button) throws IOException {
        if (mouseCapture.button(pointerButton(button), true)) return;
        if (CleanroomClientBootstrap.backend().screenMouseClicked(this, mouseX, mouseY, button)) return;
        float x = mouseX / effectiveUiScale();
        float y = mouseY / effectiveUiScale();
        boolean consumed = inputHandle.pointerPressed(x, y, 0, pointerButton(button));
        if (!consumed) super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    protected void mouseReleased(int mouseX, int mouseY, int state) {
        if (mouseCapture.button(pointerButton(state), false)) return;
        if (CleanroomClientBootstrap.backend().screenMouseReleased(this, mouseX, mouseY, state)) return;
        float x = mouseX / effectiveUiScale();
        float y = mouseY / effectiveUiScale();
        inputHandle.pointerReleased(x, y, 0, pointerButton(state));
        super.mouseReleased(mouseX, mouseY, state);
    }

    @Override
    public void handleMouseInput() throws IOException {
        float mouseX = Mouse.getEventX() * width / (float) Math.max(1, Minecraft.getMinecraft().displayWidth);
        float mouseY = height - Mouse.getEventY() * height / (float) Math.max(1, Minecraft.getMinecraft().displayHeight) - 1.0f;
        int wheel = mouseCapture.active() ? 0 : Mouse.getEventDWheel();
        // The frame already delivered this notch (see deliverWheel); the tick event is a duplicate.
        if (wheel != 0 && wheelTracker.swallow(wheel, System.nanoTime())) wheel = 0;
        if (wheel != 0 && CleanroomClientBootstrap.backend().screenMouseScrolled(this,
                mouseX, mouseY, wheel / 120.0)) return;
        super.handleMouseInput();
        float logicalX = mouseX / effectiveUiScale();
        float logicalY = mouseY / effectiveUiScale();
        if (wheel != 0) {
            inputHandle.pointerScrolled(logicalX, logicalY, 0.0f, wheel / 120.0f,
                    currentModifiers(), 0);
        }
    }

    @Override
    public void handleKeyboardInput() throws IOException {
        super.handleKeyboardInput();
        int keyCode = Keyboard.getEventKey();
        int coreKeyCode = CleanroomKeyCodes.toCore(keyCode);
        if (coreKeyCode == KeyCodes.ESCAPE && !Keyboard.getEventKeyState() && mouseCapture.escape(false)) return;
        int modifiers = currentModifiers();
        if (keyCode != Keyboard.KEY_NONE && !Keyboard.getEventKeyState() && coreKeyCode >= 0
                && keyboardInputHandler != null
                && keyboardInputHandler.keyReleased(coreKeyCode, 0, modifiers)) return;
        if (keyCode != Keyboard.KEY_NONE && !Keyboard.getEventKeyState() && coreKeyCode >= 0) {
            inputHandle.keyReleased(coreKeyCode, 0, currentModifiers());
        }
    }

    @Override
    protected void keyTyped(char typedChar, int keyCode) throws IOException {
        int key = CleanroomKeyCodes.toCore(keyCode);
        if (key == KeyCodes.ESCAPE && mouseCapture.escape(true)) return;
        int modifiers = currentModifiers();
        boolean keyConsumed = false;
        if (keyboardInputHandler != null) {
            keyConsumed = key >= 0 && keyboardInputHandler.keyPressed(key, 0, modifiers);
            if (typedChar >= 32 && keyboardInputHandler.textInput(typedChar, modifiers)) return;
        }
        if (key >= 0 && DebugHotkeys.handle(uiContext, key, modifiers)) return;
        if (CleanroomClientBootstrap.backend().screenKeyTyped(this, typedChar, keyCode, modifiers)) return;
        boolean inputConsumed = false;
        if (!keyConsumed && key >= 0) inputConsumed = inputHandle.keyPressed(key, 0, modifiers);
        if (typedChar >= 32) inputConsumed = inputHandle.textInput(typedChar, modifiers) || inputConsumed;
        if (inputConsumed || keyConsumed) return;
        super.keyTyped(typedChar, keyCode);
    }

    @Override
    public void onGuiClosed() {
        if (closed) return;
        closed = true;
        mouseCapture.clear();
        if (uiContext instanceof DefaultUIContext context && context.mouseCapture() == mouseCapture) {
            context.mouseCapture(null);
        }
        Keyboard.enableRepeatEvents(false);
        CleanroomClientBootstrap.backend().resetCursor();
        renderCache.close();
        renderBackend.close();
        inputHandle.clear();
        root.dispose();
        closeAction.run();
    }

    private float effectiveUiScale() {
        float configured = source.hasCustomUiScale()
                ? source.uiScale()
                : uiContext.scaleProvider().scale();
        return CleanroomRenderMath.effectiveUiScale(configured, source.scaleWithGameGui(),
                Minecraft.getMinecraft().displayWidth, width);
    }

    CleanroomWidgetScreen defaultFont(FontFace font) {
        defaultFont = font == null ? MinecraftFonts.defaultFace() : font;
        renderBackend.defaultFont(defaultFont);
        return this;
    }

    CleanroomWidgetScreen keyboardInputHandler(KeyboardInputHandler handler) {
        keyboardInputHandler = handler;
        return this;
    }

    private void attachContext(Widget widget) {
        if (widget instanceof WidgetBase base) base.setUiContextInternal(uiContext);
        for (Widget child : widget.children()) attachContext(child);
    }

}
