package dev.sixik.unigui.impl.render.shaders;

import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderSource;
import dev.sixik.unigui.xaml.pack.PackShaders;
import dev.sixik.unigui.xaml.shader.GeneratedShader;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

/** Общие помощники бэкендов шейдеров: освобождение правленых программ, кэш исходников, запасной шейдер. */
class ShaderBackendHelpersTest {
    @Test
    void anEditedShaderFreesItsPreviousProgram() {
        ShaderGenerations generations = new ShaderGenerations();
        ShaderSource first = ShaderSource.fragment("glow", "void main() {}");
        ShaderSource edited = ShaderSource.fragment("glow", "void main() { }");
        assertEquals(ShaderGenerations.NONE, generations.use("glow", first.intId()));
        assertEquals(ShaderGenerations.NONE, generations.use("glow", first.intId()), "the same source frees nothing");
        assertEquals(first.intId(), generations.use("glow", edited.intId()));
        assertEquals(ShaderGenerations.NONE, generations.use("other", 42));
        assertEquals(ShaderGenerations.NONE, generations.use("third", 42));
        assertEquals(ShaderGenerations.NONE, generations.use("other", 43), "42 is still drawn as 'third'");
    }

    @Test
    void sourcesAreReadAgainOnlyAfterAWhile() {
        long[] now = {0};
        AtomicInteger reads = new AtomicInteger();
        ShaderSourceCache cache = new ShaderSourceCache(() -> now[0]);
        ShaderHandle glow = ShaderHandle.resource("mypack:glow");
        java.util.function.Function<ShaderHandle, ShaderSource> read = handle -> {
            reads.incrementAndGet();
            return reads.get() == 1 ? null : ShaderSource.fragment(handle.id(), "void main() {}");
        };
        assertNull(cache.resolve(glow, read));
        assertNull(cache.resolve(glow, read), "a missing file is remembered too");
        assertEquals(1, reads.get());
        now[0] = ShaderSourceCache.LIFETIME_NANOS;
        assertNotNull(cache.resolve(glow, read), "a file added later shows up");
        assertEquals(2, reads.get());

        ShaderHandle embedded = ShaderHandle.source("preview", "void main() {}", "void main() {}");
        cache.resolve(embedded, read);
        cache.resolve(embedded, read);
        assertEquals(4, reads.get(), "an embedded source is never cached");
        cache.clear();
        cache.resolve(glow, read);
        assertEquals(5, reads.get());
    }

    @Test
    void aGraphWithAFallbackCarriesASolidShader() {
        GeneratedShader generated = new GeneratedShader("ui.background", 330, "#version 330\nvoid main() {}", null,
                List.of(), 0xFF203040);
        ShaderSource source = PackShaders.source("glow", generated);
        ShaderSource fallback = source.fallback();
        assertNotNull(fallback);
        assertTrue(fallback.fragmentSource().startsWith("#version 150"), "the fallback runs where 330 does not");
        assertTrue(fallback.fragmentSource().contains("0.1254902, 0.1882353, 0.2509804, 1.0"), fallback.fragmentSource());
        assertNotEquals(source.intId(), fallback.intId());
        assertSame(fallback, source.copy().fallback());
        assertNull(PackShaders.source("glow", new GeneratedShader("ui.background", 150, "void main() {}", null,
                List.of(), null)).fallback());
    }
}
