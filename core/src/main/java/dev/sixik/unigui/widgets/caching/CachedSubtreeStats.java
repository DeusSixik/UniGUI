package dev.sixik.unigui.widgets.caching;


public record CachedSubtreeStats(long renderCalls, long cacheHits, long cacheMisses, long textureRenders,
                                 int cachedWidth, int cachedHeight, CachedSubtreeMissReason lastMissReason) {
    public static final CachedSubtreeStats EMPTY = new CachedSubtreeStats(0L, 0L, 0L, 0L, 0, 0, CachedSubtreeMissReason.NONE);

    public CachedSubtreeStats(long renderCalls, long cacheHits, long cacheMisses, long textureRenders,
                              int cachedWidth, int cachedHeight, CachedSubtreeMissReason lastMissReason) {
        this.renderCalls = renderCalls;
        this.cacheHits = cacheHits;
        this.cacheMisses = cacheMisses;
        this.textureRenders = textureRenders;
        this.cachedWidth = cachedWidth;
        this.cachedHeight = cachedHeight;
        this.lastMissReason = lastMissReason == null ? CachedSubtreeMissReason.NONE : lastMissReason;
    }

    public float hitRate() {
        long total = cacheHits + cacheMisses;
        return total == 0L ? 0.0f : cacheHits / (float) total;
    }
}
