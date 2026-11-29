package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.docs.*;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import it.unimi.dsi.fastutil.objects.ObjectList;
import it.unimi.dsi.fastutil.objects.ObjectLists;

import java.util.Collections;
import java.util.List;

/**
 * Immutable definition of a set of synchronously played property tracks.
 */
@AiDoc(
        summary = "Immutable container of synchronized PropertyTrack definitions for multi-widget keyframe animations.",
        purpose = "Describes a reusable timeline of property tracks that can be parsed from XML or constructed in code and played via StoryboardPlayer.",
        useWhen = {
                "Bundle coordinated keyframe tracks across one or more named widgets.",
                "Share an immutable animation asset across multiple StoryboardPlayer instances."
        },
        criticalRules = {
                "Tracks cannot be null; durationSeconds() equals the maximum track duration.",
                "Storyboard is stateless: bind it to a widget tree using StoryboardPlayer to execute."
        },
        related = {"PropertyTrack", "StoryboardPlayer", "StoryboardXml", "NamedWidgetRegistry"})
@WikiPage(
        title = "Storyboard",
        slug = "storyboard",
        category = "<key:core.animation.category>",
        summary = "<key:storyboard.summary>",
        order = 50)
@WikiSection(title = "<key:storyboard.section.overview.title>", markdown = "<key:storyboard.section.overview.body>", order = 10)
@WikiExample(title = "<key:storyboard.example.basic.title>", code = "<key:storyboard.example.basic.code>", order = 10)
@WikiLink(label = "StoryboardPlayer", target = "page:storyboard-player")
@WikiLink(label = "AnimationController", target = "page:animation-controller")
public final class Storyboard {
    private final ObjectList<PropertyTrack<?>> tracks;
    private final float durationSeconds;

    public Storyboard(List<? extends PropertyTrack<?>> tracks) {
        ObjectArrayList<PropertyTrack<?>> copy = new ObjectArrayList<>();
        if (tracks != null) copy.addAll(tracks);
        float duration = 0.0f;
        for (PropertyTrack<?> track : copy) {
            if (track == null) throw new IllegalArgumentException("Storyboard не поддерживает null track.");
            duration = Math.max(duration, track.durationSeconds());
        }
        this.tracks = ObjectLists.unmodifiable(copy);
        this.durationSeconds = duration;
    }

    public static Storyboard of(PropertyTrack<?>... tracks) {
        ObjectArrayList<PropertyTrack<?>> values = new ObjectArrayList<>();
        if (tracks != null) {
            Collections.addAll(values, tracks);
        }
        return new Storyboard(values);
    }

    public ObjectList<PropertyTrack<?>> tracks() {
        return tracks;
    }

    public float durationSeconds() {
        return durationSeconds;
    }

    public boolean empty() {
        return tracks.isEmpty();
    }
}
