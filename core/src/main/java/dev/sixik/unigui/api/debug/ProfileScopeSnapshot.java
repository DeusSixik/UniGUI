package dev.sixik.unigui.api.debug;

public record ProfileScopeSnapshot(String name, int calls, long totalNanos) {
    public ProfileScopeSnapshot(String name, int calls, long totalNanos) {
        this.name = name == null || name.isBlank() ? "scope" : name;
        this.calls = Math.max(0, calls);
        this.totalNanos = Math.max(0L, totalNanos);
    }

    public float totalMillis() {
        return totalNanos / 1_000_000.0f;
    }
}
