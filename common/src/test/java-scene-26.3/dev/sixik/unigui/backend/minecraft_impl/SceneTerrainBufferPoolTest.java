package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.renderpearl.api.buffers.GpuBuffer;
import com.mojang.renderpearl.api.device.GpuDevice;
import dev.sixik.unigui.impl.render.SceneMeshData;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Tests the page lifetime against a controllable GPU fence queue. */
final class SceneTerrainBufferPoolTest {
    /** Retirement batches both spans into one fence and neither can be reused before completion. */
    @Test
    void finishFrame_overlappingDraws_recyclesAlignedRangesAfterOneFence() {
        GpuDevice device = mock(GpuDevice.class);
        GpuBuffer buffer = mock(GpuBuffer.class);
        when(device.createBuffer(any(), anyInt(), anyLong())).thenReturn(buffer);
        var fences = new ArrayDeque<Runnable>();
        var pool = new SceneTerrainBufferPool(() -> device, fences::addLast);

        var first = pool.allocate(32, null);
        var second = pool.allocate(64, null);
        assertSame(buffer, second.buffer());
        assertEquals(0, first.offset());
        assertEquals(0, second.offset() % SceneMeshData.VERTEX_BYTES);
        pool.retire(first);
        pool.retire(second);
        pool.finishFrame();

        assertEquals(1, fences.size());
        var whilePending = pool.allocate(32, null);
        assertNotEquals(first.offset(), whilePending.offset());
        assertNotEquals(second.offset(), whilePending.offset());
        fences.removeFirst().run();
        assertEquals(first.offset(), pool.allocate(32, null).offset());

        pool.close();
        verify(buffer, never()).close();
        fences.removeFirst().run();
        verify(buffer).close();
    }
}
