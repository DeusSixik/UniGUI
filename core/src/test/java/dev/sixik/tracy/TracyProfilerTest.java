package dev.sixik.tracy;

import dev.sixik.unigui.api.debug.DebugFlags;
import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.input.KeyCodes;
import dev.sixik.unigui.api.input.KeyModifiers;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.debug.DebugHotkeys;
import dev.sixik.unigui.impl.debug.FrameProfiler;
import dev.sixik.unigui.impl.debug.TracyProfiler;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Covers UniGUI profiler selection and the local Tracy protocol entry point. */
class TracyProfilerTest {
    /** The two chords select separate modes and repeated key callbacks do not toggle again. */
    @Test
    void hotkeys_switchProfilersAndConsumeRepeats() {
        var context = new DefaultUIContext();
        var frame = context.profiler();
        assertInstanceOf(FrameProfiler.class, frame);
        int ctrlShift = KeyModifiers.CONTROL | KeyModifiers.SHIFT;
        int altShift = KeyModifiers.ALT | KeyModifiers.SHIFT;
        assertFalse(DebugHotkeys.matches(KeyCodes.P, ctrlShift | KeyModifiers.ALT));
        assertTrue(DebugHotkeys.handle(context, KeyCodes.P, ctrlShift));
        assertEquals(DebugFlags.PROFILER_OVERLAY, context.debugFlags());
        context.keyboard().release(KeyCodes.P);
        assertTrue(DebugHotkeys.handle(context, KeyCodes.P, altShift));
        var tracy = context.profiler();
        assertInstanceOf(TracyProfiler.class, tracy);
        assertEquals(DebugFlags.TRACY_PROFILER, context.debugFlags());
        assertTrue(DebugHotkeys.handle(context, KeyCodes.P, altShift));
        assertSame(tracy, context.profiler());
        context.keyboard().release(KeyCodes.P);
        assertTrue(DebugHotkeys.handle(context, KeyCodes.P, ctrlShift));
        assertSame(frame, context.profiler());
        assertEquals(DebugFlags.PROFILER_OVERLAY, context.debugFlags());

        context.enableDebugFlags(DebugFlags.TRACY_PROFILER);
        assertNotSame(tracy, context.profiler());
        context.disableDebugFlags(DebugFlags.TRACY_PROFILER);
        assertSame(frame, context.profiler());
    }

    /**
     * Activates the configured local listener and receives a real Tracy welcome and compressed event block.
     *
     * @throws Exception if the loopback protocol exchange fails
     */
    @Test
    void flag_localClientReceivesFrameAndTimingScope() throws Exception {
        InetAddress loopback = InetAddress.getLoopbackAddress();
        int port;
        try (ServerSocket reserved = new ServerSocket(0, 1, loopback)) {
            port = reserved.getLocalPort();
        }
        String previousPort = System.setProperty("unigui.tracy.port", Integer.toString(port));
        try {
            var context = new DefaultUIContext().enableDebugFlags(DebugFlags.TRACY_PROFILER);
            var profiler = context.profiler();
            assertSame(ProfileScope.NOOP, profiler.scope("Disconnected"));
            try (Socket client = new Socket(loopback, port)) {
                client.setSoTimeout(3000);
                byte[] request = ByteBuffer.allocate(12).order(ByteOrder.LITTLE_ENDIAN)
                        .put(TracyProtocol.HANDSHAKE_SHIBBOLETH).putInt(TracyProtocol.PROTOCOL_VERSION).array();
                client.getOutputStream().write(request);
                InputStream input = client.getInputStream();
                assertEquals(TracyProtocol.HANDSHAKE_WELCOME, input.read());
                int welcome = TracyProtocol.WELCOME_MESSAGE_SIZE + TracyProtocol.ON_DEMAND_PAYLOAD_SIZE;
                assertEquals(welcome, input.readNBytes(welcome).length);

                long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(3);
                while (!Tracy.isConnected() && System.nanoTime() < deadline) Thread.sleep(1);
                assertTrue(Tracy.isConnected());
                profiler.beginFrame(1);
                try (var zone = profiler.scope("Scene3D.render")) {
                    assertNotSame(ProfileScope.NOOP, zone);
                }
                byte[] length = input.readNBytes(Integer.BYTES);
                assertEquals(Integer.BYTES, length.length);
                int compressed = ByteBuffer.wrap(length).order(ByteOrder.LITTLE_ENDIAN).getInt();
                assertTrue(compressed > 0 && compressed <= TracyProtocol.LZ4_SIZE);
                assertEquals(compressed, input.readNBytes(compressed).length);

                context.disableDebugFlags(DebugFlags.TRACY_PROFILER);
                assertInstanceOf(FrameProfiler.class, context.profiler());
            }
        } finally {
            Tracy.shutdown();
            if (previousPort == null) System.clearProperty("unigui.tracy.port");
            else System.setProperty("unigui.tracy.port", previousPort);
        }
    }
}
