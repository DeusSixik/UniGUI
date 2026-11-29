package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.buffers.GpuBufferSlice;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;

import java.nio.ByteBuffer;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Gives each scene pass an exclusive uniform buffer until its last draw has completed.
 */
final class SceneUniformStream implements AutoCloseable {
    /**
     * Number of buffers kept for reuse across passes.
     */
    private static final int BUFFER_COUNT = 3;
    /**
     * Smallest reusable buffer size in bytes.
     */
    private static final int MIN_BYTES = 4096;
    /**
     * GPU debug label for both pooled and temporary allocations.
     */
    private static final Supplier<String> LABEL = () -> "UniGUI scene uniforms";
    /**
     * Device supplier resolved on the render thread when uploading.
     */
    private final Supplier<GpuDevice> device;
    /**
     * Schedules work after preceding GPU commands have completed.
     */
    private final Consumer<Runnable> afterGpu;
    /**
     * Reusable slots backed by lazily allocated buffers.
     */
    private final Slot[] slots = new Slot[BUFFER_COUNT];
    /**
     * Slot leased to the current pass, until all its draws have been submitted.
     */
    private Slot active;
    /**
     * Whether the stream has been disposed. Busy slots close when their fence signals.
     */
    private boolean closed;

    /**
     * Creates a stream backed by Minecraft's render-thread fence queue.
     */
    SceneUniformStream() {
        this(RenderSystem::getDevice, RenderSystem::queueFencedTask);
    }

    /**
     * Creates a stream using a device and a completion queue.
     *
     * @param device   returns the active GPU device
     * @param afterGpu schedules a callback on the render thread after all preceding draws complete
     */
    SceneUniformStream(Supplier<GpuDevice> device, Consumer<Runnable> afterGpu) {
        this.device = device;
        this.afterGpu = afterGpu;
        for (int i = 0; i < slots.length; i++) slots[i] = new Slot(true);
    }

    /**
     * Uploads the pass's uniform data at byte offset zero, which satisfies any uniform alignment.
     * If every pooled slot is still in use, creates a temporary buffer that will be freed after this pass.
     *
     * @param data uniform data from position to limit
     * @return GPU range owned by this pass through its final draw
     * @throws IllegalStateException    if called after close or before submitting the preceding pass
     * @throws IllegalArgumentException if there are no bytes to upload
     */
    GpuBufferSlice upload(ByteBuffer data) {
        if (closed || active != null) throw new IllegalStateException("Scene uniform stream cannot start a pass");
        int length = data.remaining();
        if (length == 0) throw new IllegalArgumentException("Empty scene uniform upload");
        GpuDevice gpu = device.get();
        Slot slot = available(length);
        if (slot == null) {
            slot = new Slot(false);
            slot.buffer = gpu.createBuffer(LABEL, GpuBuffer.USAGE_UNIFORM, data);
            active = slot;
            return slot.buffer.slice(0, length);
        }
        if (slot.buffer == null || slot.buffer.size() < length) {
            // Round up to a power of two to absorb small changes in the number of visible draws.
            long capacity = Math.max(MIN_BYTES, Long.highestOneBit(2L * length - 1));
            GpuBuffer previous = slot.buffer;
            slot.buffer = gpu.createBuffer(LABEL, GpuBuffer.USAGE_UNIFORM | GpuBuffer.USAGE_COPY_DST, capacity);
            if (previous != null) previous.close();
        }
        slot.busy = true;
        active = slot;
        GpuBufferSlice slice = slot.buffer.slice(0, length);
        gpu.createCommandEncoder().writeToBuffer(slice, data);
        return slice;
    }

    /**
     * Finds a ready slot, preferring one whose existing buffer fits the upload.
     *
     * @param length bytes to upload
     * @return ready slot, or null if all pooled slots are busy
     */
    private Slot available(int length) {
        Slot available = null;
        for (Slot slot : slots) {
            if (slot.busy) continue;
            if (slot.buffer != null && slot.buffer.size() >= length) return slot;
            if (available == null) available = slot;
        }
        return available;
    }

    /**
     * Queues buffer recycling after the pass's last draw has been submitted.
     */
    void finishPass() {
        if (active == null) return;
        afterGpu.accept(active);
        active = null;
    }

    /**
     * Closes idle slots immediately and lets pending fences close the busy ones.
     */
    @Override
    public void close() {
        closed = true;
        finishPass();
        for (Slot slot : slots) {
            if (!slot.busy) slot.closeBuffer();
        }
    }

    /**
     * One buffer lease, also used as the fence callback to avoid allocating a task per pass.
     */
    private final class Slot implements Runnable {
        /**
         * True for retained slots, false for one-pass overflow buffers.
         */
        private final boolean pooled;
        /**
         * Current allocation, or null when the slot has no GPU storage.
         */
        private GpuBuffer buffer;
        /**
         * Whether a pooled slot may still be referenced by queued commands.
         */
        private boolean busy;

        /**
         * @param pooled whether this slot is kept for reuse after completion
         */
        private Slot(boolean pooled) {
            this.pooled = pooled;
        }

        /**
         * Closes the allocation and clears its reference.
         */
        private void closeBuffer() {
            if (buffer == null) return;
            buffer.close();
            buffer = null;
        }

        /**
         * Recycles or closes the allocation once preceding GPU commands have completed.
         */
        @Override
        public void run() {
            busy = false;
            if (!pooled || closed) closeBuffer();
        }
    }
}
