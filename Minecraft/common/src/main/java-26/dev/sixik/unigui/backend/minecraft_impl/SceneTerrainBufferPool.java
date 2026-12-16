package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.blaze3d.GpuOutOfMemoryException;
import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import dev.sixik.unigui.impl.render.SceneMeshData;

import java.util.ArrayList;
import java.util.function.Consumer;
import java.util.function.Supplier;

import static dev.sixik.unigui.backend.minecraft_impl.SceneTracyMetrics.PreparationMetric.BUFFER_CREATE;

/**
 * Packs direct terrain meshes into shared GPU buffers and recycles their spans after a fence.
 */
final class SceneTerrainBufferPool implements AutoCloseable {
    /**
     * Page size in bytes, rounded down to a vertex stride so all starts align to a vertex and an index.
     */
    private static final int PAGE_BYTES = (8 * 1024 * 1024 / SceneMeshData.VERTEX_BYTES) * SceneMeshData.VERTEX_BYTES;
    /**
     * Maximum resident pages, just under 320 MiB. Larger working sets use ordinary buffers for overflow.
     */
    private static final int MAX_PAGES = 40;
    /**
     * Empty pages retained for the next camera movement.
     */
    private static final int IDLE_PAGES = 2;
    /**
     * GPU resource label.
     */
    private static final Supplier<String> LABEL = () -> "UniGUI direct terrain geometry";
    /**
     * Resolves the current device on the render thread.
     */
    private final Supplier<GpuDevice> device;
    /**
     * Schedules render-thread work after all previously submitted commands complete.
     */
    private final Consumer<Runnable> afterGpu;
    /**
     * Live pages in their allocation order.
     */
    private final ArrayList<Page> pages = new ArrayList<>();
    /**
     * Evicted spans awaiting a fence after the last submitted draw.
     */
    private Allocation retired;
    /**
     * Number of pages with no live or in-flight spans.
     */
    private int emptyPages;
    /**
     * Whether all pages are scheduled for disposal.
     */
    private boolean closed;
    /**
     * Prevents retrying a failed page allocation for every mesh in one scene pass.
     */
    private boolean allocationFailed;

    /**
     * Uses the active Minecraft device and its fence queue.
     */
    SceneTerrainBufferPool() {
        this(RenderSystem::getDevice, RenderSystem::queueFencedTask);
    }

    /**
     * Creates a pool backed by a device and a render-thread completion queue.
     *
     * @param device   supplies the active GPU device
     * @param afterGpu schedules a callback after preceding GPU work completes
     */
    SceneTerrainBufferPool(Supplier<GpuDevice> device, Consumer<Runnable> afterGpu) {
        this.device = device;
        this.afterGpu = afterGpu;
    }

    /**
     * Reserves room for one mesh's consecutive vertex and index arrays.
     *
     * @param bytes   combined geometry size in bytes
     * @param profile optional aggregate color-pass timings
     * @return allocation, or null when the mesh should use its own buffers
     */
    Allocation allocate(int bytes, SceneTracyMetrics.Preparation profile) {
        if (bytes <= 0 || bytes > PAGE_BYTES) return null;
        int stride = SceneMeshData.VERTEX_BYTES;
        int reserved = Math.ceilDiv(bytes, stride) * stride;
        for (int i = 0; i < pages.size(); i++) {
            Page page = pages.get(i);
            boolean empty = page.ranges.empty();
            int offset = page.ranges.take(reserved);
            if (offset < 0) continue;
            if (empty) emptyPages--;
            return new Allocation(page, offset, reserved);
        }
        if (pages.size() >= MAX_PAGES || allocationFailed) return null;

        long start = profile == null ? 0 : System.nanoTime();
        GpuBuffer buffer;
        try {
            buffer = device.get().createBuffer(LABEL,
                    GpuBuffer.USAGE_VERTEX | GpuBuffer.USAGE_INDEX | GpuBuffer.USAGE_COPY_DST, PAGE_BYTES);
        } catch (GpuOutOfMemoryException failure) {
            allocationFailed = true;
            return null;
        } finally {
            if (profile != null) profile.add(BUFFER_CREATE, System.nanoTime() - start);
        }
        Page page = new Page(buffer, new TerrainBufferRanges(PAGE_BYTES));
        pages.add(page);
        return new Allocation(page, page.ranges.take(reserved), reserved);
    }

    /**
     * Holds an evicted span until the pass that last used it has completed.
     *
     * @param allocation span to recycle
     */
    void retire(Allocation allocation) {
        allocation.next = retired;
        retired = allocation;
    }

    /**
     * Queues one completion callback for all spans evicted after a scene render.
     */
    void finishFrame() {
        allocationFailed = false;
        if (retired == null) return;
        Allocation pending = retired;
        afterGpu.accept(() -> recycle(pending));
        retired = null;
    }

    /**
     * Returns previously evicted spans once their draws have completed.
     *
     * @param pending spans covered by the completed fence
     */
    private void recycle(Allocation pending) {
        if (closed) return;
        for (Allocation allocation = pending; allocation != null; allocation = allocation.next) {
            Page page = allocation.page;
            page.ranges.release(allocation.offset, allocation.reserved);
            if (!page.ranges.empty()) continue;
            if (emptyPages < IDLE_PAGES) emptyPages++;
            else {
                pages.remove(page);
                page.buffer.close();
            }
        }
    }

    /**
     * Retires all pages together after the last submitted GPU work.
     */
    @Override
    public void close() {
        closed = true;
        retired = null;
        if (pages.isEmpty()) return;
        Page[] pending = pages.toArray(Page[]::new);
        afterGpu.accept(() -> {
            for (Page page : pending) page.buffer.close();
        });
        pages.clear();
        emptyPages = 0;
    }

    /**
     * One mesh's span in a page, also linked into its eventual retirement callback.
     */
    static final class Allocation {
        /**
         * Page containing both geometry arrays.
         */
        private final Page page;
        /**
         * Offset in bytes of the vertex array.
         */
        private final int offset;
        /**
         * Span length in bytes including end padding.
         */
        private final int reserved;
        /**
         * Next retired span covered by the same fence.
         */
        private Allocation next;

        /**
         * @param page     backing page
         * @param offset   start of the vertex array in bytes
         * @param reserved total reserved bytes including alignment padding
         */
        private Allocation(Page page, int offset, int reserved) {
            this.page = page;
            this.offset = offset;
            this.reserved = reserved;
        }

        /**
         * @return shared buffer containing both vertices and indices
         */
        GpuBuffer buffer() {
            return page.buffer;
        }

        /**
         * @return offset of the vertex array in bytes
         */
        int offset() {
            return offset;
        }
    }

    /**
     * @param buffer shared vertex and index storage
     * @param ranges spans available for reuse
     */
    private record Page(GpuBuffer buffer, TerrainBufferRanges ranges) {
    }
}
