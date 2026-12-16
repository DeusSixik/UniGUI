package dev.sixik.unigui.demo.ui.scene;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerEvent;
import dev.sixik.unigui.api.event.PointerExitedEvent;
import dev.sixik.unigui.api.event.PointerMovedEvent;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.event.PointerReleasedEvent;
import dev.sixik.unigui.api.event.ScrollEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.FlexWrap;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.scene.BlockNode;
import dev.sixik.unigui.api.scene.StructureNode;
import dev.sixik.unigui.editorkit.scene.SceneTransformGizmo;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.TextBlock;
import dev.sixik.unigui.widgets.interaction.Checkbox;
import dev.sixik.unigui.widgets.interaction.ToggleButton;
import dev.sixik.unigui.widgets.rendering.Scene3D;

/**
 * Интерактивный пример редактирования блоков и переключения между орбитальной и свободной камерами.
 */
public final class SceneGizmoDemo extends Box {
    /**
     * Вьюпорт, принимающий выбор объектов и клавиатурный ввод.
     */
    private final Scene3D viewport = new Scene3D().highlightBlocks(true);
    /**
     * Оси и кольца выбранного объекта.
     */
    private final SceneTransformGizmo gizmo = new SceneTransformGizmo(viewport, true);
    /**
     * Переключатель свободной камеры.
     */
    private final Checkbox flyMode = new Checkbox("Spectator Camera");
    /** Enables toggled relative mouse look in spectator mode. */
    private final Checkbox lockMouse = new Checkbox("Lock mouse");
    /**
     * Короткая подсказка для активной камеры.
     */
    private final TextBlock help = new TextBlock();
    /**
     * Кнопка активного режима трансформации.
     */
    private ToggleButton activeTool;
    /**
     * Whether the transform gizmo owns the active drag.
     */
    private boolean draggingGizmo;
    /**
     * Идентификатор указателя, захваченного для текущего жеста.
     */
    private int dragPointer;

    /**
     * Собирает сцену с тремя редактируемыми блоками и панелью управления.
     *
     * @param blocks идентификаторы блоков текущей версии Minecraft.
     */
    public SceneGizmoDemo(SceneShowcase.Blocks blocks) {
        themeEnabled(false);
        layout(style -> style.widthPercent(100).flexShrink(0));
        viewport.layout(style -> style.widthPercent(100).height(340).flexShrink(0));
        viewport.fit(ImageFit.STRETCH);
        viewport.focusable(true);
        viewport.clearColor().set(0.042f, 0.063f, 0.099f, 1);
        viewport.camera().setPerspective((float) Math.toRadians(45), 0.15f, 120);
        viewport.orbit().setOrbit(new MutableVec3(0, 0.55f, 0), 10, 0.64, 0.48);
        viewport.maxZoomDistance(36);

        StructureNode floor = new StructureNode();
        for (int x = -3; x < 4; x++) {
            for (int z = -2; z < 3; z++) {
                floor.setBlock(x, -1, z, (x + z) % 2 == 0 ? blocks.floor() : blocks.roof());
            }
        }
        BlockNode furnace = block(blocks.furnace(), 0, 0);
        BlockNode log = block(blocks.pillar(), -2, 0.6f);
        BlockNode lamp = block(blocks.light(), 2, -0.6f);
        viewport.scene().addRoot(floor).addRoot(furnace).addRoot(log).addRoot(lamp);
        gizmo.select(furnace);
        viewport.onNodeClick(event -> {
            if (event.node() instanceof BlockNode block) gizmo.select(block);
        });
        viewport.painter((context, width, height) -> gizmo.paint(context));
        viewport.on(PointerPressedEvent.TYPE, this::press);
        viewport.on(PointerMovedEvent.TYPE, this::move);
        viewport.on(PointerReleasedEvent.TYPE, this::release);
        viewport.on(PointerExitedEvent.TYPE, event -> gizmo.clearHover());
        viewport.on(ScrollEvent.TYPE, event -> {
            if (event.phase() == EventPhase.TARGET && draggingGizmo) event.cancel();
        });

        HBox toolbar = new HBox();
        toolbar.spacing(6);
        toolbar.layout(style -> style.widthPercent(100).flexWrap(FlexWrap.WRAP).alignItems(Align.CENTER));
        toolbar.addChild(tool("Move", SceneTransformGizmo.Mode.MOVE));
        toolbar.addChild(tool("Rotate", SceneTransformGizmo.Mode.ROTATE));
        toolbar.addChild(tool("Scale", SceneTransformGizmo.Mode.SCALE));
        flyMode.layout(style -> style.height(22).flexShrink(0));
        flyMode.onCheckedChanged(event -> setFlyMode(event.newValue()));
        toolbar.addChild(flyMode);
        lockMouse.layout(style -> style.height(22).flexShrink(0));
        lockMouse.onCheckedChanged(event -> {
            viewport.mouseCaptureMode(event.newValue() ? Scene3D.MouseCaptureMode.TOGGLE : Scene3D.MouseCaptureMode.NONE);
            updateHelp();
            focusViewport();
        });
        toolbar.addChild(lockMouse);
        setFlyMode(false);

        VBox column = new VBox();
        column.spacing(7);
        column.layout(style -> style.widthPercent(100));
        column.addChild(toolbar);
        column.addChild(viewport);
        column.addChild(help);
        addChild(column);
    }

    /**
     * Создаёт блок с точкой опоры в центре.
     *
     * @param state идентификатор блока.
     * @param x     мировая позиция центра по X, в блоках.
     * @param z     мировая позиция центра по Z, в блоках.
     * @return блок, стоящий на полу при Y = 0.
     */
    private static BlockNode block(String state, float x, float z) {
        BlockNode node = new BlockNode(state);
        node.setOrigin(0.5f, 0.5f, 0.5f).setPosition(x, 0.5f, z);
        return node;
    }

    /**
     * Создаёт переключатель, оставляющий активным ровно один инструмент.
     *
     * @param label текст кнопки.
     * @param mode  режим гизмо, который включает кнопка.
     * @return переключатель инструмента.
     */
    private ToggleButton tool(String label, SceneTransformGizmo.Mode mode) {
        ToggleButton button = new ToggleButton(label);
        button.layout(style -> style.size(56, 22).flexShrink(0));
        if (activeTool == null) {
            activeTool = button;
            button.silentChecked(true);
        }
        button.onCheckedChanged(event -> {
            if (activeTool == button) {
                button.silentChecked(true);
                focusViewport();
                return;
            }
            finishDrag();
            activeTool.silentChecked(false);
            activeTool = button;
            gizmo.mode(mode);
            gizmo.space(mode == SceneTransformGizmo.Mode.SCALE
                    ? SceneTransformGizmo.Space.LOCAL : SceneTransformGizmo.Space.GLOBAL);
            focusViewport();
        });
        return button;
    }

    /**
     * Switches between built-in flight and orbit input.
     *
     * @param enabled true to enter free flight
     */
    private void setFlyMode(boolean enabled) {
        finishDrag();
        viewport.cameraMode(enabled ? Scene3D.CameraMode.FLY : Scene3D.CameraMode.ORBIT);
        lockMouse.enabled(enabled);
        if (enabled) focusViewport();
        updateHelp();
    }

    /** Updates the viewport controls hint for the current camera and mouse settings. */
    private void updateHelp() {
        if (viewport.cameraMode() == Scene3D.CameraMode.ORBIT) {
            help.text("Drag away from the gizmo to orbit · Scroll to zoom");
        } else if (viewport.mouseCaptureMode() == Scene3D.MouseCaptureMode.TOGGLE) {
            help.text("WASD to fly · Space / Shift to rise or descend · Right-click to lock · Esc to release");
        } else {
            help.text("WASD to fly · Space / Shift to rise or descend · Ctrl to boost · Right-drag to look");
        }
    }

    /**
     * Переводит фокус на сцену после действий с панелью управления.
     */
    private void focusViewport() {
        if (uiContext() != null) uiContext().focusManager().requestFocus(viewport);
    }

    /**
     * Captures the pointer when a primary press starts a gizmo transform.
     *
     * @param event press in viewport-local coordinates
     */
    private void press(PointerPressedEvent event) {
        if (!onViewport(event) || event.isCancelled() || uiContext() == null) return;
        if (draggingGizmo) {
            event.cancel();
            return;
        }
        if (uiContext().capturedPointer(event.pointerId()) != null) return;
        if (event.button() != PointerButton.PRIMARY || !gizmo.begin(event.localX(), event.localY())) return;
        draggingGizmo = true;
        dragPointer = event.pointerId();
        uiContext().capturePointer(dragPointer, viewport);
        event.cancel();
    }

    /**
     * Updates the gizmo hover or the active transform.
     *
     * @param event pointer movement in viewport-local coordinates
     */
    private void move(PointerMovedEvent event) {
        if (!onViewport(event)) return;
        UIContext context = uiContext();
        if (context == null) return;
        if (!draggingGizmo) {
            if (context.capturedPointer(event.pointerId()) == null) gizmo.hover(event.localX(), event.localY());
            return;
        }
        if (event.pointerId() != dragPointer) return;
        gizmo.drag(event.localX(), event.localY());
        event.cancel();
    }

    /**
     * Completes the transform when its pointer releases the primary button.
     *
     * @param event pointer release in viewport-local coordinates
     */
    private void release(PointerReleasedEvent event) {
        if (!onViewport(event) || !draggingGizmo || event.button() != PointerButton.PRIMARY || dragPointer != event.pointerId()) return;
        gizmo.drag(event.localX(), event.localY());
        finishDrag();
        event.cancel();
    }

    /**
     * Освобождает указатель и снимает активную ручку.
     */
    private void finishDrag() {
        if (!draggingGizmo) return;
        UIContext context = uiContext();
        if (context != null) context.releasePointer(dragPointer, viewport);
        draggingGizmo = false;
        gizmo.end();
    }

    /**
     * Проверяет, что событие адресовано самому вьюпорту.
     *
     * @param event маршрутизированное событие указателя.
     * @return true в фазе TARGET на вьюпорте.
     */
    private boolean onViewport(PointerEvent event) {
        return event.phase() == EventPhase.TARGET && event.target() == viewport;
    }

    /**
     * Ends a gizmo drag when its viewport loses focus or pointer capture.
     *
     * @param frame current UI frame
     */
    @Override
    public void tick(FrameContext frame) {
        if (!visible()) return;
        UIContext context = uiContext();
        if (draggingGizmo && (context == null || !context.focusManager().isFocused(viewport)
                || context.capturedPointer(dragPointer) != viewport)) {
            finishDrag();
        }
        super.tick(frame);
    }

    /**
     * Освобождает захваченный указатель при удалении демо со страницы.
     */
    @Override
    public void dispose() {
        finishDrag();
        super.dispose();
    }

}
