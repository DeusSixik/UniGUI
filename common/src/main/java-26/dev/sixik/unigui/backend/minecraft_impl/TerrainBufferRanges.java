package dev.sixik.unigui.backend.minecraft_impl;

import java.util.Arrays;

/**
 * Free byte ranges of one terrain buffer, ordered by offset and coalesced after release.
 */
final class TerrainBufferRanges {
    /**
     * Total capacity in bytes.
     */
    private final int capacity;
    /**
     * Start offsets of live free ranges.
     */
    private int[] offsets = new int[16];
    /**
     * Length in bytes of each free range.
     */
    private int[] lengths = new int[16];
    /**
     * Number of entries in both arrays.
     */
    private int count = 1;
    /**
     * Largest available contiguous range, in bytes.
     */
    private int largest;

    /**
     * @param capacity initial free span, in bytes
     */
    TerrainBufferRanges(int capacity) {
        this.capacity = capacity;
        lengths[0] = largest = capacity;
    }

    /**
     * Takes the first contiguous range large enough to fit the request. Alignment is set by
     * the caller through the initial capacity and each request length.
     *
     * @param length requested positive byte count
     * @return allocated byte offset, or -1 when no contiguous span fits
     */
    int take(int length) {
        if (largest < length) return -1;
        for (int i = 0; i < count; i++) {
            int available = lengths[i];
            if (available < length) continue;
            int offset = offsets[i];
            if (available == length) remove(i);
            else {
                offsets[i] += length;
                lengths[i] -= length;
            }
            if (available == largest) {
                largest = 0;
                for (int j = 0; j < count; j++) largest = Math.max(largest, lengths[j]);
            }
            return offset;
        }
        return -1;
    }

    /**
     * Returns an allocated span and merges it with adjacent free spans.
     *
     * @param offset allocation start in bytes
     * @param length allocation length in bytes
     * @throws IllegalArgumentException if the range is outside the page or overlaps free space
     */
    void release(int offset, int length) {
        int index = Arrays.binarySearch(offsets, 0, count, offset);
        int next = -index - 1;
        int end = offset + length;
        if (index >= 0 || offset < 0 || length <= 0 || end < offset || end > capacity
                || (next > 0 && offset < offsets[next - 1] + lengths[next - 1])
                || (next < count && end > offsets[next])) {
            throw new IllegalArgumentException("Invalid terrain buffer release");
        }
        if (next > 0 && offset == offsets[next - 1] + lengths[next - 1]) {
            if (next < count && end == offsets[next]) {
                length += lengths[next];
                remove(next);
            }
            lengths[next - 1] += length;
            largest = Math.max(largest, lengths[next - 1]);
        } else if (next < count && end == offsets[next]) {
            offsets[next] = offset;
            lengths[next] += length;
            largest = Math.max(largest, lengths[next]);
        } else {
            if (count == offsets.length) {
                offsets = Arrays.copyOf(offsets, count * 2);
                lengths = Arrays.copyOf(lengths, count * 2);
            }
            System.arraycopy(offsets, next, offsets, next + 1, count - next);
            System.arraycopy(lengths, next, lengths, next + 1, count - next);
            offsets[next] = offset;
            lengths[next] = length;
            count++;
            largest = Math.max(largest, length);
        }
    }

    /**
     * @return true when the entire page is free
     */
    boolean empty() {
        return largest == capacity;
    }

    /**
     * Removes one free-range entry from both arrays.
     *
     * @param index index of the entry to remove
     */
    private void remove(int index) {
        count--;
        System.arraycopy(offsets, index + 1, offsets, index, count - index);
        System.arraycopy(lengths, index + 1, lengths, index, count - index);
    }
}
