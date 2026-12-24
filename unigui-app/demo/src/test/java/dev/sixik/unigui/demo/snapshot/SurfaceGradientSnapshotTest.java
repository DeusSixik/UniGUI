package dev.sixik.unigui.demo.snapshot;

import dev.sixik.unigui.xaml.Xaml;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class SurfaceGradientSnapshotTest {
    @Test
    void aRoundedGradientHasNoInternalEdgesAtFractionalScale(@TempDir Path directory) throws IOException {
        var box = Xaml.load("<Box radius='6' backgroundGradient='horizontal #FF0000 #0000FF'/>");
        var renderer = new SnapshotRenderer(box, 80, 24, 1.5f);
        renderer.settle(2);
        Path file = directory.resolve("surface.png");
        renderer.write(file);
        var image = ImageIO.read(file.toFile());
        assertEquals(0, image.getRGB(0, 0) & 0xFFFFFF);
        assertTrue((image.getRGB(2, 18) >> 16 & 255) > 230);
        assertTrue((image.getRGB(117, 18) & 255) > 230);
        for (int x = 1; x < 119; x++) {
            int middle = image.getRGB(x, 18);
            for (int y = 10; y < 26; y++) {
                assertEquals(middle, image.getRGB(x, y), "Seam at " + x + ", " + y);
            }
        }
    }
}
