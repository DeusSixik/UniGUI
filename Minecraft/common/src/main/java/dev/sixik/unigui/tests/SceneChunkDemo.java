package dev.sixik.unigui.tests;

import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.KeyPressedEvent;
import dev.sixik.unigui.api.event.ScrollEvent;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.layout.Align;
import dev.sixik.unigui.api.layout.Justify;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableQuat;
import dev.sixik.unigui.api.math.MutableVec3;
import dev.sixik.unigui.api.render.ImageFit;
import dev.sixik.unigui.api.render.UiRenderPolicy;
import dev.sixik.unigui.api.scene.AmbientLight;
import dev.sixik.unigui.api.scene.DirectionalLight;
import dev.sixik.unigui.api.scene.DirectionalShadows;
import dev.sixik.unigui.api.scene.StructureNode;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.backend.minecraft_impl.ChunkPreviewData;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftClientCompat;
import dev.sixik.unigui.backend.minecraft_impl.MinecraftWidgetScreen;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.Button;
import dev.sixik.unigui.widgets.interaction.TextField;
import dev.sixik.unigui.widgets.rendering.Scene3D;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Interactive 3D chunk preview demo for {@code /unigui scene chunk}.
 * Generates vanilla 26.3 terrain for any seed with WASD flight and relative mouse look,
 * or displays {@code Need open in world} centered when opened outside an active world.
 */
public final class SceneChunkDemo extends Box {
    private static final float LOOK_SPEED = 0.0055f;
    private static final float DEFAULT_SPEED = 22.0f;
    private static final float MIN_SPEED = 4.0f;
    private static final float MAX_SPEED = 192.0f;
    private static final int DEFAULT_ZONE_CHUNKS = 3;
    private static final int MAX_ZONE_CHUNKS = 32;

    private final Scene3D viewport = new Scene3D();
    private final TextField seedField = new TextField();
    private final TextField chunkXField = new TextField();
    private final TextField chunkZField = new TextField();
    private final TextField zoneField = new TextField();
    private final Label statusLabel = new Label();
    private final Label centerMessageLabel = new Label("Need open in world");
    private final Box centerOverlay = new Box();
    private final AtomicLong generationSerial = new AtomicLong();

    private StructureNode activeChunkNode;
    private int lastSurfaceY = 72;
    private float lastCenterX = 8.0f;
    private float lastCenterZ = 8.0f;
    private float lastSpan = 48.0f;

    SceneChunkDemo() {
        this(MinecraftClientCompat.hasChunkPreviewWorld(), true);
    }

    SceneChunkDemo(boolean inWorld, boolean autoGenerate) {
        layout(style -> style.widthPercent(100.0f).heightPercent(100.0f));
        background(MutableColor.rgba(0.055f, 0.082f, 0.125f, 1.0f));
        backgroundVisible(true);

        viewport.layout(style -> style.widthPercent(100.0f).height(0.0f).flexGrow(1.0f));
        viewport.fit(ImageFit.STRETCH);
        viewport.cameraMode(Scene3D.CameraMode.FLY)
                .mouseCaptureMode(Scene3D.MouseCaptureMode.TOGGLE)
                .flySpeed(DEFAULT_SPEED)
                .flyLookSensitivity(LOOK_SPEED);
        viewport.clearColor().set(0.055f, 0.082f, 0.125f, 1.0f);
        viewport.camera().setPerspective((float) Math.toRadians(60.0), 0.15f, 1024.0f);

        viewport.scene()
                .setAmbientLight(new AmbientLight(0xDCEBFF, 0.62f))
                .setDirectionalLight(new DirectionalLight(-0.65f, -1.0f, 0.48f, 0xFFF3DE, 0.92f))
                .setMinecraftBlockLighting(true);

        resetCameraPose();

        viewport.on(ScrollEvent.TYPE, this::onViewportScroll);

        centerOverlay.layout(style -> style
                .widthPercent(100.0f)
                .heightPercent(100.0f)
                .justifyContent(Justify.CENTER)
                .alignItems(Align.CENTER));
        centerOverlay.backgroundVisible(false);

        Box centerCard = new Box();
        centerCard.layout(style -> style.padding(28.0f, 16.0f));
        centerCard.background(MutableColor.rgba(0.06f, 0.08f, 0.12f, 0.92f));
        centerCard.backgroundVisible(true);
        centerCard.borderColor(MutableColor.rgba(0.32f, 0.50f, 0.78f, 0.85f));
        centerCard.borderWidth(1.5f);
        centerCard.borderVisible(true);
        centerCard.radius(6.0f);
        centerMessageLabel.color(MutableColor.rgba(0.96f, 0.97f, 1.0f, 1.0f));
        centerMessageLabel.font(null, 20.0f);
        centerCard.addChild(centerMessageLabel);
        centerOverlay.addChild(centerCard);

        if (!inWorld) {
            addChild(centerOverlay);
            return;
        }

        centerOverlay.visibility(Visibility.COLLAPSED);

        long initialSeed = autoGenerate ? MinecraftClientCompat.currentChunkWorldSeed() : 12345L;
        int initialChunkX = autoGenerate ? MinecraftClientCompat.currentPlayerChunkX() : 0;
        int initialChunkZ = autoGenerate ? MinecraftClientCompat.currentPlayerChunkZ() : 0;
        seedField.text(Long.toString(initialSeed));
        chunkXField.text(Integer.toString(initialChunkX));
        chunkZField.text(Integer.toString(initialChunkZ));
        zoneField.text("3x3");

        VBox shell = new VBox();
        shell.spacing(6.0f);
        shell.layout(style -> style.widthPercent(100.0f).heightPercent(100.0f).padding(10.0f));
        shell.backgroundVisible(false);
        shell.addChild(buildToolbar());
        shell.addChild(viewport);
        shell.addChild(buildFooter());

        addChild(shell);
        addChild(centerOverlay);

        if (autoGenerate) {
            triggerGeneration();
        }
    }

    /**
     * Opens the chunk preview screen on the Minecraft client thread.
     */
    public static void open() {
        Minecraft.getInstance().execute(() -> {
            MinecraftWidgetScreen screen = new MinecraftWidgetScreen(
                    Component.literal("UniGUI 3D Chunk Preview"), new SceneChunkDemo());
            screen.renderPolicy(UiRenderPolicy.continuous());
            MinecraftClientCompat.setScreen(screen);
        });
    }

    static long parseSeed(String text) {
        if (text == null) return ThreadLocalRandom.current().nextLong();
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return ThreadLocalRandom.current().nextLong();
        try {
            return Long.parseLong(trimmed);
        } catch (NumberFormatException ignored) {
            return trimmed.hashCode();
        }
    }

    private static int parseCoord(String text, int fallback) {
        if (text == null || text.trim().isEmpty()) return fallback;
        try {
            return Integer.parseInt(text.trim());
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    static int[] parseZoneSize(String text) {
        if (text == null) return new int[]{DEFAULT_ZONE_CHUNKS, DEFAULT_ZONE_CHUNKS};
        String trimmed = text.trim();
        if (trimmed.isEmpty()) return new int[]{DEFAULT_ZONE_CHUNKS, DEFAULT_ZONE_CHUNKS};
        String[] parts = trimmed.split("[xXхХ*,\\s]+");
        if (parts.length == 1) {
            int single = parseZoneAxis(parts[0]);
            return new int[]{single, single};
        }
        if (parts.length >= 2) {
            return new int[]{parseZoneAxis(parts[0]), parseZoneAxis(parts[1])};
        }
        return new int[]{DEFAULT_ZONE_CHUNKS, DEFAULT_ZONE_CHUNKS};
    }

    private static int parseZoneAxis(String token) {
        if (token == null || token.isEmpty()) return DEFAULT_ZONE_CHUNKS;
        try {
            int value = Integer.parseInt(token);
            return Math.max(1, Math.min(MAX_ZONE_CHUNKS, value));
        } catch (NumberFormatException ignored) {
            return DEFAULT_ZONE_CHUNKS;
        }
    }

    private VBox buildToolbar() {
        VBox topCard = new VBox();
        topCard.spacing(6.0f);
        topCard.layout(style -> style.widthPercent(100.0f).padding(10.0f, 8.0f).flexShrink(0.0f));
        topCard.background(MutableColor.rgba(0.07f, 0.10f, 0.15f, 0.95f));
        topCard.backgroundVisible(true);
        topCard.borderColor(MutableColor.rgba(0.28f, 0.36f, 0.48f, 0.85f));
        topCard.borderWidth(1.0f);
        topCard.borderVisible(true);
        topCard.radius(6.0f);

        HBox row = new HBox();
        row.spacing(6.0f);
        row.layout(style -> style.widthPercent(100.0f).alignItems(Align.CENTER));

        Label seedLbl = new Label("Seed:");
        seedLbl.color(MutableColor.rgba(0.84f, 0.89f, 0.96f, 1.0f));
        seedField.placeholder("Enter seed...");
        seedField.layout(style -> style.width(180.0f).height(26.0f));
        bindSubmitEnter(seedField);

        Label cxLbl = new Label("X:");
        cxLbl.color(MutableColor.rgba(0.84f, 0.89f, 0.96f, 1.0f));
        chunkXField.layout(style -> style.width(56.0f).height(26.0f));
        bindSubmitEnter(chunkXField);

        Label czLbl = new Label("Z:");
        czLbl.color(MutableColor.rgba(0.84f, 0.89f, 0.96f, 1.0f));
        chunkZField.layout(style -> style.width(56.0f).height(26.0f));
        bindSubmitEnter(chunkZField);

        Label zoneLbl = new Label("Zone:");
        zoneLbl.color(MutableColor.rgba(0.84f, 0.89f, 0.96f, 1.0f));
        zoneField.placeholder("3x3");
        zoneField.layout(style -> style.width(72.0f).height(26.0f));
        bindSubmitEnter(zoneField);

        Button generateBtn = new Button("Generate");
        generateBtn.layout(style -> style.height(26.0f).padding(10.0f, 0.0f));
        generateBtn.onClick(e -> {
            triggerGeneration();
            focusViewport();
        });

        Button randomBtn = new Button("Random");
        randomBtn.layout(style -> style.height(26.0f).padding(10.0f, 0.0f));
        randomBtn.onClick(e -> {
            long randomSeed = ThreadLocalRandom.current().nextLong();
            seedField.text(Long.toString(randomSeed));
            triggerGeneration();
            focusViewport();
        });

        Button resetCamBtn = new Button("Reset Cam");
        resetCamBtn.layout(style -> style.height(26.0f).padding(10.0f, 0.0f));
        resetCamBtn.onClick(e -> {
            resetCameraPose();
            focusViewport();
        });

        row.addChild(seedLbl);
        row.addChild(seedField);
        row.addChild(cxLbl);
        row.addChild(chunkXField);
        row.addChild(czLbl);
        row.addChild(chunkZField);
        row.addChild(zoneLbl);
        row.addChild(zoneField);
        row.addChild(generateBtn);
        row.addChild(randomBtn);
        row.addChild(resetCamBtn);

        statusLabel.text("Ready");
        statusLabel.color(MutableColor.rgba(0.75f, 0.85f, 0.98f, 1.0f));

        topCard.addChild(row);
        topCard.addChild(statusLabel);
        return topCard;
    }

    private Box buildFooter() {
        Box bottomBar = new Box();
        bottomBar.layout(style -> style.widthPercent(100.0f).padding(10.0f, 5.0f).flexShrink(0.0f));
        bottomBar.background(MutableColor.rgba(0.07f, 0.10f, 0.15f, 0.85f));
        bottomBar.backgroundVisible(true);
        bottomBar.borderColor(MutableColor.rgba(0.28f, 0.36f, 0.48f, 0.65f));
        bottomBar.borderWidth(1.0f);
        bottomBar.borderVisible(true);
        bottomBar.radius(5.0f);
        Label controlsHint = new Label(
                "RMB: Lock Mouse · Esc: Release · WASD: Move · Space/Shift: Up/Down · Ctrl: Boost · Scroll: Speed");
        controlsHint.color(MutableColor.rgba(0.82f, 0.88f, 0.95f, 1.0f));
        bottomBar.addChild(controlsHint);
        return bottomBar;
    }

    private void bindSubmitEnter(TextField field) {
        field.on(KeyPressedEvent.TYPE, event -> {
            if (event.phase() == EventPhase.TARGET
                    && (event.keyCode() == KeyCodes.ENTER || event.keyCode() == KeyCodes.KEYPAD_ENTER)) {
                triggerGeneration();
                focusViewport();
                event.cancel();
            }
        });
    }

    private void triggerGeneration() {
        if (!MinecraftClientCompat.hasChunkPreviewWorld()) {
            centerMessageLabel.text("Need open in world");
            centerOverlay.visibility(Visibility.VISIBLE);
            return;
        }
        long seed = parseSeed(seedField.text());
        int chunkX = parseCoord(chunkXField.text(), 0);
        int chunkZ = parseCoord(chunkZField.text(), 0);
        int[] zone = parseZoneSize(zoneField.text());
        chunkXField.text(Integer.toString(chunkX));
        chunkZField.text(Integer.toString(chunkZ));
        zoneField.text(zone[0] + "x" + zone[1]);

        long requestId = generationSerial.incrementAndGet();
        statusLabel.text("Generating " + zone[0] + "x" + zone[1] + " chunks around (" + chunkX + ", " + chunkZ
                + ") with seed " + seed + "...");

        MinecraftClientCompat.generatePreviewChunk(seed, chunkX, chunkZ, zone[0], zone[1]).whenComplete((data, error) -> {
            Minecraft.getInstance().execute(() -> {
                if (requestId != generationSerial.get()) return;
                if (error != null) {
                    Throwable cause = error.getCause() != null ? error.getCause() : error;
                    if ("Need open in world".equals(cause.getMessage())) {
                        centerMessageLabel.text("Need open in world");
                        centerOverlay.visibility(Visibility.VISIBLE);
                    }
                    statusLabel.text("Generation failed: " + cause.getMessage());
                    return;
                }
                applyGeneratedChunk(data);
            });
        });
    }

    /**
     * Applies a generated snapshot on the client thread, retaining the terrain root for later refreshes.
     *
     * @param data the completed terrain snapshot, or null when unavailable
     */
    void applyGeneratedChunk(ChunkPreviewData data) {
        if (data == null) return;

        boolean firstChunk = activeChunkNode == null;
        if (firstChunk) {
            StructureNode node = new StructureNode().setTerrainRendering(true).setOcclusionCulling(true);
            node.replaceSections(data.sections());
            viewport.scene().addRoot(node);
            activeChunkNode = node;
        } else {
            activeChunkNode.replaceSections(data.sections());
        }
        centerOverlay.visibility(Visibility.COLLAPSED);

        int sizeX = data.sizeX();
        int sizeZ = data.sizeZ();
        int chunksX = Math.max(1, sizeX / 16);
        int chunksZ = Math.max(1, sizeZ / 16);
        int originX = -(chunksX / 2) * 16;
        int originZ = -(chunksZ / 2) * 16;
        lastSurfaceY = data.surfaceY();
        lastCenterX = originX + sizeX * 0.5f;
        lastCenterZ = originZ + sizeZ * 0.5f;
        lastSpan = Math.max(sizeX, sizeZ);
        float shadowSize = Math.max(64.0f, lastSpan * 1.6f);
        viewport.scene().setDirectionalShadows(
                new DirectionalShadows(lastCenterX, lastSurfaceY, lastCenterZ, shadowSize, 2048, 0.0015f, 0.85f));

        if (firstChunk) {
            resetCameraPose();
            focusViewport();
        }

        statusLabel.text("Chunks " + chunksX + "x" + chunksZ + " around (" + data.chunkX() + ", " + data.chunkZ()
                + ") · Seed: " + data.seed() + " · " + data.nonAirCount() + " blocks · " + data.generationMs()
                + " ms · Speed: " + Math.round(viewport.flySpeed()));
    }

    private void resetCameraPose() {
        float offset = Math.max(36.0f, Math.min(160.0f, lastSpan * 0.95f));
        float heightOffset = Math.max(24.0f, Math.min(96.0f, lastSpan * 0.65f));
        MutableVec3 eye = new MutableVec3(lastCenterX + offset, lastSurfaceY + heightOffset, lastCenterZ + offset);
        MutableVec3 target = new MutableVec3(lastCenterX, lastSurfaceY - 4.0f, lastCenterZ);
        double dx = target.x() - eye.x();
        double dy = target.y() - eye.y();
        double dz = target.z() - eye.z();
        double horiz = Math.hypot(dx, dz);
        double yaw = Math.atan2(-dx, -dz);
        double pitch = Math.atan2(dy, horiz);
        viewport.camera().setPose(eye.x(), eye.y(), eye.z(), new MutableQuat().setYawPitch(yaw, pitch));
    }

    private void focusViewport() {
        UIContext context = uiContext();
        if (context != null) {
            context.focusManager().requestFocus(viewport);
        }
    }

    /**
     * Adjusts the preview's flight speed without changing the camera pose.
     *
     * @param event wheel input routed to the preview viewport
     */
    private void onViewportScroll(ScrollEvent event) {
        if (event.phase() != EventPhase.TARGET || event.target() != viewport || event.isCancelled()) return;
        float delta = event.deltaY();
        if (delta != 0.0f && Float.isFinite(delta)) {
            float factor = delta > 0 ? 1.2f : (1.0f / 1.2f);
            viewport.flySpeed(Math.max(MIN_SPEED, Math.min(MAX_SPEED, viewport.flySpeed() * factor)));
            event.cancel();
        }
    }

    /**
     * Cancels pending generation results before disposing of the preview.
     */
    @Override
    public void dispose() {
        generationSerial.incrementAndGet();
        super.dispose();
    }

    Scene3D viewport() {
        return viewport;
    }

    Label centerMessageLabel() {
        return centerMessageLabel;
    }

    Box centerOverlay() {
        return centerOverlay;
    }

    StructureNode activeChunkNode() {
        return activeChunkNode;
    }
}
