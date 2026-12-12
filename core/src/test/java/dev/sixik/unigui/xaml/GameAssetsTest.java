package dev.sixik.unigui.xaml;

import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.widget.visual.BackgroundKind;
import dev.sixik.unigui.widgets.containers.Box;
import dev.sixik.unigui.xaml.component.ParamType;
import dev.sixik.unigui.xaml.edit.GameAssets;
import dev.sixik.unigui.xaml.edit.ImageSize;
import dev.sixik.unigui.xaml.edit.ValueEditing;
import dev.sixik.unigui.xaml.pack.PackShaders;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Ассеты редактора: размер картинки, шейдеры пака, вид поля и тип переменной. */
final class GameAssetsTest {
    @Test
    void pngSizeIsReadFromTheHeaderOnly() {
        byte[] header = ByteBuffer.allocate(ImageSize.HEADER)
                .put(new byte[]{(byte) 0x89, 'P', 'N', 'G', 13, 10, 26, 10}).putInt(13).put("IHDR".getBytes(StandardCharsets.US_ASCII))
                .putInt(48).putInt(24).array();
        assertEquals(new ImageSize(48, 24), ImageSize.png(header).orElseThrow());
        assertTrue(ImageSize.png(new byte[]{1, 2, 3}).isEmpty());
        assertTrue(ImageSize.png(new byte[ImageSize.HEADER]).isEmpty());
    }

    @Test
    void onlyInterfaceShadersAreOffered() {
        assertTrue(GameAssets.drawsInterface("#version 150\nin vec2 uv;\nout vec4 FragColor;"));
        assertTrue(GameAssets.drawsInterface("varying vec2 uv;"));
        assertFalse(GameAssets.drawsInterface("in vec2 texCoord0;\nout vec4 fragColor;"));
        assertFalse(GameAssets.drawsInterface("uniform sampler2D SourceTexture;\nin vec2 uv;"), "a screen effect needs the screen");
        assertFalse(GameAssets.drawsInterface(null));
    }

    @Test
    void withoutAGameThereAreNoAssets() {
        GameAssets.install(null);
        for (GameAssets.Kind kind : GameAssets.Kind.values()) assertEquals(List.of(), GameAssets.current().ids(kind));
        assertNull(GameAssets.current().texture("minecraft:textures/block/stone.png"));
    }

    @Test
    void packShadersAreFoundByTheirNameInTheFolder() {
        Map<String, byte[]> files = Map.of("shaders/fx/glow.fsh", "fragment".getBytes(StandardCharsets.UTF_8),
                "shaders/fx/glow.vsh", "vertex".getBytes(StandardCharsets.UTF_8));
        PackShaders shaders = new PackShaders(files::get);
        assertNotNull(shaders.loadOrNull(ShaderHandle.resource("fx/glow.fsh")));
        assertEquals("fragment", shaders.loadOrNull(ShaderHandle.resource("fx/glow")).fragmentSource());
        assertTrue(shaders.loadOrNull(ShaderHandle.resource("fx/glow")).hasVertexSource(), "the quad covers the widget, not the screen");
        assertNull(shaders.loadOrNull(ShaderHandle.resource("other.fsh")));
        assertNull(shaders.loadOrNull(ShaderHandle.resource("minecraft:fx/glow.fsh")), "a full id belongs to the game");
    }

    @Test
    void aVariableCanHoldAShader() {
        assertEquals("shader", ParamType.parse("shader").toString());
        assertTrue(ParamType.parse("shader").textual());
        ValueEditing.Editor editor = ValueEditing.editorForType("shader", null);
        assertEquals(GameAssets.Kind.SHADER, ValueEditing.assetOf("glow", editor).orElseThrow());
    }

    @Test
    void choosingABackgroundTurnsItOn() {
        Box box = new Box();
        box.backgroundVisible(false);
        box.backgroundShader(ShaderHandle.resource("a:b"));
        assertTrue(box.backgroundVisible());
        box.backgroundVisible(false);
        box.backgroundKind(BackgroundKind.NONE);
        assertFalse(box.backgroundVisible(), "None must not bring the background back");
    }
}
