package dev.sixik.unigui.widgets.rendering;

import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.xaml.Xaml;
import dev.sixik.unigui.xaml.format.XamlFormat;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.preview.Preview;
import dev.sixik.unigui.xaml.snapshot.Snapshotter;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Проверяет настройки камеры и создание Scene3D через путь предпросмотра редактора.
 */
final class Scene3DXamlTest {
    /**
     * Допуск при конвертации углов из градусов в радианы и обратно, в градусах.
     */
    private static final double DEGREES_EPSILON = 1e-9;

    /**
     * Загружает позу камеры, параметры текстуры и наложенный UI.
     */
    @Test
    void preview_withCameraAndOverlay_createsConfiguredScene() {
        var document = XamlFormat.INSTANCE.read("""
                <Scene3D width="320" height="200" camera="fixed" yaw="30" pitch="25" distance="8"
                         farClip="128" maxZoomDistance="60" highlightObjects="true"
                         updateMode="every-frame" resolutionScale="2">
                    <Label text="overlay"/>
                </Scene3D>
                """);
        try (Preview preview = new Preview(Xaml.defaultSchema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(document).shown(), preview::error);
            Scene3D scene = assertInstanceOf(Scene3D.class, preview.root().orElseThrow());

            assertFalse(scene.cameraControls());
            assertEquals(30, Math.toDegrees(scene.orbit().yaw()), DEGREES_EPSILON);
            assertEquals(25, Math.toDegrees(scene.orbit().pitch()), DEGREES_EPSILON);
            assertEquals(8, scene.orbit().distance(), 0);
            assertEquals(128, scene.camera().far(), 0);
            assertEquals(60, scene.maxZoomDistance(), 0);
            assertTrue(scene.highlightObjects());
            assertEquals(RenderToTexture.UpdateMode.EVERY_FRAME, scene.updateMode());
            assertEquals(2, scene.resolutionScale(), 0);
            assertEquals("overlay", assertInstanceOf(Label.class, scene.content()).text());
        }
    }

    /**
     * Round-trips flight and relative mouse settings through the editor schema.
     */
    @Test
    void preview_withFlyCamera_roundTripsFlightSettings() {
        var document = XamlFormat.INSTANCE.read("""
                <Scene3D camera="fly" flySpeed="22" flyLookSensitivity="0.007"
                         mouseCaptureMode="toggle" mouseCaptureButton="middle"/>
                """);
        try (Preview preview = new Preview(Xaml.defaultSchema(), LoadOptions.DEFAULT)) {
            assertTrue(preview.show(document).shown(), preview::error);
            Scene3D scene = assertInstanceOf(Scene3D.class, preview.root().orElseThrow());
            var snapshot = new Snapshotter(Xaml.defaultSchema()).snapshot(scene);
            assertTrue(preview.show(snapshot.document()).shown(), preview::error);
            Scene3D restored = assertInstanceOf(Scene3D.class, preview.root().orElseThrow());
            assertEquals(Scene3D.CameraMode.FLY, restored.cameraMode());
            assertEquals(22.0f, restored.flySpeed(), 0.0f);
            assertEquals(0.007f, restored.flyLookSensitivity(), 0.0f);
            assertEquals(Scene3D.MouseCaptureMode.TOGGLE, restored.mouseCaptureMode());
            assertEquals(PointerButton.MIDDLE, restored.mouseCaptureButton());
        }
    }
}
