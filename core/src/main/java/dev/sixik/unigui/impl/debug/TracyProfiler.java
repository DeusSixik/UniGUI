package dev.sixik.unigui.impl.debug;

import dev.sixik.unigui.api.backend.UniGuiRuntime;
import dev.sixik.unigui.api.debug.ProfileScope;
import dev.sixik.unigui.api.debug.UiProfiler;
import dev.sixik.unigui.shadow.tracy.Tracy;

import java.io.UncheckedIOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Routes the active UI context's frame markers and timing scopes to Tracy.
 */
public final class TracyProfiler implements UiProfiler {
    /**
     * Standard TCP port used by Tracy GUI for local captures.
     */
    private static final int DEFAULT_PORT = 8086;
    /**
     * Stable Tracy source locations shared across UI contexts and profiler activations.
     */
    private static final Map<String, Integer> LOCATIONS = new ConcurrentHashMap<>();
    /**
     * Whether startup has been tried during this activation of the debug mode.
     */
    private boolean attempted;

    /**
     * Registers one stable Tracy source location for a named scope.
     *
     * @param name label supplied by the UI or render backend
     * @return registered Tracy location ID
     */
    private static int registerLocation(String name) {
        return Tracy.registerLocation(name, name, "UniGUI", 0, 0);
    }

    /**
     * Publishes the boundary between UI frames.
     *
     * @param frameIndex logical UI frame index. Tracy tracks its own frame sequence
     */
    @Override
    public void beginFrame(long frameIndex) {
        if (connectedSession() != 0) Tracy.frameMark();
    }

    /**
     * Publishes a begin event and returns a closeable scope for the same connection.
     *
     * @param name scope label shown in the Tracy timeline
     * @return the open scope, or a no-op scope while disconnected
     */
    @Override
    public ProfileScope scope(String name) {
        int session = connectedSession();
        if (session == 0) return ProfileScope.NOOP;
        int location = LOCATIONS.computeIfAbsent(name == null || name.isBlank() ? "scope" : name,
                TracyProfiler::registerLocation);
        Tracy.zoneBegin(location, session);
        return new Zone(session);
    }

    /**
     * Lazily starts the shared local listener on the first profiled operation.
     *
     * @return active Tracy connection generation or zero if disconnected
     */
    public int connectedSession() {
        if (!attempted) {
            attempted = true;
            int port = Integer.getInteger("unigui.tracy.port", DEFAULT_PORT);
            try {
                Tracy.startLocal(port);
                UniGuiRuntime.logger(TracyProfiler.class).info("UniGUI Tracy profiler ready on local port {}", port);
            } catch (UncheckedIOException | IllegalArgumentException failure) {
                UniGuiRuntime.logger(TracyProfiler.class).warn("UniGUI Tracy profiler could not start: {}", failure.getMessage());
            }
        }
        return Tracy.connectionId();
    }

    /**
     * Emits at most one end event, even if a caller closes a scope twice.
     */
    private static final class Zone implements ProfileScope {
        /**
         * Connection generation that owns this scope, or zero after close.
         */
        private int session;

        /**
         * @param session active Tracy connection generation
         */
        private Zone(int session) {
            this.session = session;
        }

        /**
         * {@inheritDoc}
         */
        @Override
        public void close() {
            Tracy.zoneEnd(session);
            session = 0;
        }
    }
}
