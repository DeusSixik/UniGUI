package dev.sixik.unigui.api.animation;

import dev.sixik.unigui.api.core.UiDispatcher;
import dev.sixik.unigui.api.docs.*;
import it.unimi.dsi.fastutil.objects.Object2ObjectMap;
import it.unimi.dsi.fastutil.objects.Object2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.objects.ObjectCollection;
import it.unimi.dsi.fastutil.objects.ObjectIterator;

/**
 * Compact registry of active animations belonging to a single owner.
 *
 * <p>The registry belongs to the UI thread. When the controller is configured with a
 * {@link UiDispatcher}, mutating operations invoked from another thread are automatically posted
 * to the dispatcher. On the UI thread, no extra task is created and the operation executes immediately.</p>
 *
 * <p>This applies to {@link #play(Object, PlayableAnimation)}, stopping, clearing, and updating
 * animations. Read methods are intended to be called from the UI thread so the underlying FastUtil
 * map is not read concurrently while being modified.</p>
 */
@AiDoc(
        summary = "Keyed registry managing active PlayableAnimation instances for a widget or screen.",
        purpose = "Tracks active animations by key or scoped key, replaces and cancels previous entries on conflict, and advances/prunes them each tick.",
        useWhen = {
                "Drive multiple concurrent or keyed animations on a single widget or UI root.",
                "Isolate independent animation channels (e.g., built-in properties vs. storyboards) using playScoped/stopScope."
        },
        criticalRules = {
                "Mutating methods marshal onto UiDispatcher when called off the UI thread; read methods (get, values, hasActiveAnimations, size) must be called on the UI thread.",
                "Playing an animation under an existing key cancels the previous animation for that key."
        },
        related = {"PlayableAnimation", "UiDispatcher", "AnimationClock", "StoryboardPlayer"})
@WikiPage(
        title = "AnimationController",
        slug = "animation-controller",
        category = "<key:core.animation.category>",
        summary = "<key:animation.controller.summary>",
        order = 10)
@WikiSection(title = "<key:animation.controller.section.overview.title>", markdown = "<key:animation.controller.section.overview.body>", order = 10)
@WikiExample(title = "<key:animation.controller.example.basic.title>", code = "<key:animation.controller.example.basic.code>", order = 10)
@WikiLink(label = "Tween", target = "page:tween")
@WikiLink(label = "StoryboardPlayer", target = "page:storyboard-player")
@WikiLink(label = "WidgetBase", target = "page:widget-base")
public final class AnimationController {
    private final Object2ObjectOpenHashMap<Object, PlayableAnimation> animations = new Object2ObjectOpenHashMap<>();
    private volatile UiDispatcher dispatcher;

    /**
     * Creates a controller that executes directly on the caller's thread.
     */
    public AnimationController() {
    }

    /**
     * Creates a controller bound to a UI-thread dispatcher.
     *
     * @param dispatcher UI-thread dispatcher; {@code null} leaves direct execution enabled
     */
    public AnimationController(UiDispatcher dispatcher) {
        this.dispatcher = dispatcher;
    }

    /**
     * Binds the controller to a UI-thread dispatcher.
     *
     * <p>Should be called when creating or attaching the owner to a UI context. Changing the
     * dispatcher itself must occur on the UI thread before concurrent use of the controller.</p>
     *
     * @param dispatcher UI-thread dispatcher; {@code null} disables automatic marshaling
     * @return this controller
     */
    public AnimationController dispatcher(UiDispatcher dispatcher) {
        this.dispatcher = dispatcher;
        return this;
    }

    /**
     * @return current dispatcher, or {@code null} when direct execution is used
     */
    public UiDispatcher dispatcher() {
        return dispatcher;
    }

    /**
     * @return {@code true} if the controller is executing on the UI thread
     */
    public boolean isUiThread() {
        UiDispatcher current = dispatcher;
        return current == null || current.isUiThread();
    }

    /**
     * Registers or replaces an animation under the given key.
     */
    public void play(Object key, PlayableAnimation animation) {
        if (key == null || animation == null) return;
        UiDispatcher current = dispatcher;
        if (current != null && !current.isUiThread()) {
            current.execute(() -> playNow(key, animation));
            return;
        }
        playNow(key, animation);
    }

    /**
     * Registers an animation in an isolated key scope.
     */
    public void playScoped(int scope, Object key, boolean identity, PlayableAnimation animation) {
        if (key == null || animation == null) return;
        play(new ScopedKey(scope, key, identity), animation);
    }

    /**
     * Stops and removes the animation for the given key.
     */
    public void stop(Object key) {
        if (key == null) return;
        UiDispatcher current = dispatcher;
        if (current != null && !current.isUiThread()) {
            current.execute(() -> stopNow(key));
            return;
        }
        stopNow(key);
    }

    /**
     * Stops an animation in an isolated key scope.
     */
    public void stopScoped(int scope, Object key, boolean identity) {
        if (key == null) return;
        stop(new ScopedKey(scope, key, identity));
    }

    /**
     * Stops all animations belonging to the given key scope.
     */
    public void stopScope(int scope) {
        UiDispatcher current = dispatcher;
        if (current != null && !current.isUiThread()) {
            current.execute(() -> stopScopeNow(scope));
            return;
        }
        stopScopeNow(scope);
    }

    /**
     * Stops and clears all active animations.
     */
    public void clear() {
        UiDispatcher current = dispatcher;
        if (current != null && !current.isUiThread()) {
            current.execute(this::clearNow);
            return;
        }
        clearNow();
    }

    /**
     * Returns the active animation for a key without removing it. Must be called on the UI thread.
     */
    public PlayableAnimation get(Object key) {
        return key == null ? null : animations.get(key);
    }

    /**
     * Returns the active animation from an isolated key scope. Must be called on the UI thread.
     */
    public PlayableAnimation getScoped(int scope, Object key, boolean identity) {
        return key == null ? null : get(new ScopedKey(scope, key, identity));
    }

    /**
     * Returns a live collection view of active animations without copying. Must be used on the UI thread.
     */
    public ObjectCollection<PlayableAnimation> values() {
        return animations.values();
    }

    /**
     * Stops all animations that are instances of the given type.
     */
    public void stopAllOf(Class<?> type) {
        if (type == null) return;
        UiDispatcher current = dispatcher;
        if (current != null && !current.isUiThread()) {
            current.execute(() -> stopAllOfNow(type));
            return;
        }
        stopAllOfNow(type);
    }

    /**
     * Advances all active animations by a single frame delta.
     */
    public void update(float deltaSeconds) {
        float delta = AnimationClock.sanitizeDelta(deltaSeconds);
        UiDispatcher current = dispatcher;
        if (current != null && !current.isUiThread()) {
            current.execute(() -> updateNow(delta));
            return;
        }
        updateNow(delta);
    }

    /**
     * Advances all active animations using the given clock source.
     */
    public void update(AnimationClock clock) {
        update(clock == null ? 0.0f : clock.deltaSeconds());
    }

    /**
     * @return whether any animations are currently active; must be called on the UI thread
     */
    public boolean hasActiveAnimations() {
        return !animations.isEmpty();
    }

    /**
     * @return number of active animations; must be called on the UI thread
     */
    public int size() {
        return animations.size();
    }

    private void playNow(Object key, PlayableAnimation animation) {
        PlayableAnimation previous = animations.put(key, animation);
        if (previous != null && previous != animation) previous.cancel();
    }

    private void stopNow(Object key) {
        PlayableAnimation animation = animations.remove(key);
        if (animation != null) animation.cancel();
    }

    private void stopScopeNow(int scope) {
        ObjectIterator<Object2ObjectMap.Entry<Object, PlayableAnimation>> iterator = animations.object2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            Object2ObjectMap.Entry<Object, PlayableAnimation> entry = iterator.next();
            if (entry.getKey() instanceof ScopedKey scoped && scoped.scope == scope) {
                entry.getValue().cancel();
                iterator.remove();
            }
        }
    }

    private void clearNow() {
        for (PlayableAnimation animation : animations.values()) animation.cancel();
        animations.clear();
    }

    private void stopAllOfNow(Class<?> type) {
        ObjectIterator<Object2ObjectMap.Entry<Object, PlayableAnimation>> iterator = animations.object2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            PlayableAnimation animation = iterator.next().getValue();
            if (type.isInstance(animation)) {
                animation.cancel();
                iterator.remove();
            }
        }
    }

    private void updateNow(float delta) {
        ObjectIterator<Object2ObjectMap.Entry<Object, PlayableAnimation>> iterator = animations.object2ObjectEntrySet().iterator();
        while (iterator.hasNext()) {
            PlayableAnimation animation = iterator.next().getValue();
            animation.update(delta);
            if (animation.isFinished()) iterator.remove();
        }
    }

    private record ScopedKey(int scope, Object key, boolean identity) {

        @Override
        public int hashCode() {
            int valueHash = identity ? System.identityHashCode(key) : key.hashCode();
            return 31 * scope + valueHash;
        }

        @Override
        public boolean equals(Object object) {
            if (!(object instanceof ScopedKey matchedScopedKey1) || scope != matchedScopedKey1.scope() || identity != matchedScopedKey1.identity())
                return false;
            return identity ? key == matchedScopedKey1.key() : key.equals(matchedScopedKey1.key());
        }
    }
}