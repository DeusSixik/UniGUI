package dev.sixik.unigui.api.debug;

import java.util.Collections;
import java.util.List;

public record ProfilerSnapshot(long frameIndex, List<ProfileScopeSnapshot> scopes) {
    public static final ProfilerSnapshot EMPTY = new ProfilerSnapshot(0L, Collections.emptyList());

    public ProfilerSnapshot(long frameIndex, List<ProfileScopeSnapshot> scopes) {
        this.frameIndex = frameIndex;
        this.scopes = scopes == null ? Collections.emptyList() : List.copyOf(scopes);
    }
}
