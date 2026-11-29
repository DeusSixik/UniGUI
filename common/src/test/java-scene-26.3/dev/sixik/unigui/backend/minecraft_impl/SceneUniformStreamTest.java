package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.buffers.GpuBufferSlice;
import com.mojang.renderpearl.api.commands.CommandEncoder;
import com.mojang.renderpearl.api.device.GpuDevice;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.nio.ByteBuffer;
import java.util.ArrayDeque;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Exercises color passes still in flight across scene renders without a live GPU device. */
final class SceneUniformStreamTest {
    /** Mock device supplying buffers sized to the allocation request. */
    private final GpuDevice device = mock(GpuDevice.class);
    /** Completion callbacks held until the test signals the corresponding fences. */
    private final ArrayDeque<Runnable> fences = new ArrayDeque<>();
    /** Stream backed by the simulated device and fence queue. */
    private final SceneUniformStream stream = new SceneUniformStream(() -> device, fences::addLast);

    /** Returns fresh buffers for reused slots and for temporary uploads. */
    @BeforeEach
    void setup() {
        when(device.createCommandEncoder()).thenReturn(mock(CommandEncoder.class));
        when(device.createBuffer(any(), anyInt(), anyLong())).thenAnswer(call -> buffer(call.getArgument(2)));
        when(device.createBuffer(any(), anyInt(), any(ByteBuffer.class)))
                .thenAnswer(call -> buffer(call.<ByteBuffer>getArgument(2).remaining()));
    }

    /** Completes any outstanding passes after disposing of the stream. */
    @AfterEach
    void cleanup() {
        stream.close();
        while (!fences.isEmpty()) fences.removeFirst().run();
    }

    /** Gives overlapping passes distinct buffers and only reuses a completed pooled slot. */
    @Test
    void upload_whilePreviousDrawsAreInFlight_usesFreeSlotsAndTemporaryStorage() {
        GpuBuffer first = submit(48);
        GpuBuffer second = submit(64);
        GpuBuffer third = submit(80);
        GpuBuffer overflow = submit(96);

        assertNotSame(first, second);
        assertNotSame(second, third);
        assertNotSame(first, third);
        assertEquals(96, overflow.size());
        verify(overflow, never()).close();

        fences.removeFirst().run();
        assertSame(first, submit(48));
        fences.removeFirst().run();
        fences.removeFirst().run();
        fences.removeFirst().run();
        verify(overflow).close();
    }

    /** Grows a completed slot and defers destruction of the replacement until its later draw completes. */
    @Test
    void close_withBusyBuffer_defersReleaseUntilCompletion() {
        GpuBuffer small = submit(48);
        fences.removeFirst().run();
        GpuBuffer larger = submit(5000);
        assertEquals(8192, larger.size());
        verify(small).close();

        stream.close();
        verify(larger, never()).close();
        fences.removeFirst().run();
        verify(larger).close();
    }

    /**
     * Leases a buffer and simulates submission of all draws that use it.
     *
     * @param bytes number of uniform bytes for this pass
     * @return buffer backing the uploaded slice
     */
    private GpuBuffer submit(int bytes) {
        GpuBufferSlice slice = stream.upload(ByteBuffer.allocate(bytes));
        assertEquals(0, slice.offset());
        assertEquals(bytes, slice.length());
        stream.finishPass();
        return slice.buffer();
    }

    /**
     * Creates a buffer mock that returns real slices.
     *
     * @param size allocation size in bytes
     * @return buffer mock with the requested capacity
     */
    private static GpuBuffer buffer(long size) {
        GpuBuffer buffer = mock(GpuBuffer.class);
        when(buffer.size()).thenReturn(size);
        when(buffer.slice(anyLong(), anyLong())).thenAnswer(call ->
                new GpuBufferSlice(buffer, call.getArgument(0), call.getArgument(1)));
        return buffer;
    }
}
