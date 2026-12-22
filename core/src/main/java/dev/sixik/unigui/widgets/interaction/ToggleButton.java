package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.style.StyleAnimationIds;
import dev.sixik.unigui.api.style.StyleIds;
import dev.sixik.unigui.api.style.StyleKey;
import dev.sixik.unigui.api.style.StyleKeys;
import dev.sixik.unigui.api.style.StylePart;
import dev.sixik.unigui.api.style.WidgetState;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.utils.reactive.BindingData;
import dev.sixik.unigui.api.utils.reactive.BindingKeys;
import dev.sixik.unigui.api.utils.reactive.SignalSubscription;
import dev.sixik.unigui.api.widget.render.WidgetRole;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

@AiDoc(
        summary = "Two-state push button maintaining an active checked boolean state.",
        purpose = "Allows toggling modes, features, or options with persistent visual selection feedback.",
        useWhen = {"Enabling/disabling an option or setting mode in toolbars and dialogs."},
        related = {"Button", "ToggleToolButton", "ToggleSwitch", "Checkbox"}
)
@WikiPage(
        title = "<key:toggle.button.title>",
        slug = "toggle-button",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:toggle.button.summary>",
        order = 50
)
@WikiSection(
        title = "<key:toggle.button.section.overview.title>",
        markdown = "<key:toggle.button.section.overview.body>",
        order = 10
)
@WikiExample(
        title = "<key:toggle.button.example.basic.title>",
        code = "<key:toggle.button.example.basic.code>",
        order = 10
)
@WikiLink(label = "Button", target = "page:button")
@WikiLink(label = "ToggleSwitch", target = "page:toggle-switch")
@XamlWidget("ToggleButton")
public class ToggleButton extends Button implements ToggleControl {
    /**
     * Style type id для StylePack selector/binding.
     */
    public static final String STYLE_TYPE = StyleIds.Widget.TOGGLE_BUTTON;
    private final ToggleColors colors = new ToggleColors(
            new MutableColor(0.18f, 0.45f, 0.75f, 1.0f),
            new MutableColor(0.12f, 0.12f, 0.12f, 1.0f), this::invalidateSurfaceStyle);
    private boolean checked;

    public ToggleButton() {
        this("");
    }

    public ToggleButton(String text) {
        super(text);
        onClick(event -> checked(!checked()));
    }

    public ToggleButton(RichText text) {
        this("");
        richText(text);
    }

    public boolean checked() {
        return checked;
    }

    public ToggleButton checked(boolean checked) {
        setChecked(checked, true);
        return this;
    }

    @XamlProperty(value = "checked", category = "Behavior", defaultValue = "false", description = "Initial checked state without emitting change events during XML load.")
    public ToggleButton silentChecked(boolean checked) {
        setChecked(checked, false);
        return this;
    }

    @Override
    public MutableColor checkedBackground() {
        return colors.on;
    }

    @Override
    public MutableColor uncheckedBackground() {
        return colors.off;
    }

    @Override
    protected <T> SignalSubscription createBinding(BindingData<T> key, T source) {
        if (key == BindingKeys.TOGGLE_BUTTON_CHECKED) {
            return bindChecked(BindingKeys.TOGGLE_BUTTON_CHECKED.cast(source));
        }
        return super.createBinding(key, source);
    }

    @Override
    protected <S> S instanceStyleValue(StyleKey<S> key, WidgetState state) {
        if (StyleKeys.BACKGROUND_COLOR.equals(key)) {
            S value = colors.override(key, state);
            if (value != null) return value;
        }
        return super.instanceStyleValue(key, state);
    }

    @Override
    public void previewStyleState(WidgetState state) {
        previewState(state, StylePart.TOGGLE_STATES);
    }

    @Override
    protected WidgetState styleState() {
        WidgetState state = super.styleState();
        if (previewingState()) return state;
        if (checked) state = state.and(WidgetState.CHECKED);
        return state;
    }

    @Override
    protected WidgetRole renderRole() {
        return WidgetRole.TOGGLE_BUTTON;
    }

    private void setChecked(boolean checked, boolean emitChange) {
        if (this.checked == checked) return;
        boolean oldValue = this.checked;
        this.checked = checked;
        applyTheme();
        invalidateStyleState();
        if (emitChange) {
            emit(new CheckedChangedEvent(this, oldValue, checked));
        }
    }

    /**
     * Event id, которые имеет смысл показывать для checked-контролов.
     */
    public static final class AnimationEvents {
        public static final String ON_CLICK = StyleAnimationIds.Event.ON_CLICK;
        public static final String ON_CHECKED_CHANGED = StyleAnimationIds.Event.ON_CHECKED_CHANGED;
        public static final String ON_STATE_CHANGED = StyleAnimationIds.Event.ON_STATE_CHANGED;
        public static final String ON_FOCUS = StyleAnimationIds.Event.ON_FOCUS;
        public static final String ON_BLUR = StyleAnimationIds.Event.ON_BLUR;
        public static final String ON_HOVER = StyleAnimationIds.Event.ON_HOVER;
        public static final String ON_PRESS = StyleAnimationIds.Event.ON_PRESS;
        public static final String ON_RELEASE = StyleAnimationIds.Event.ON_RELEASE;
        public static final java.util.List<String> ALL = StyleAnimationIds.Event.CHECKED_CONTROL;

        private AnimationEvents() {
        }
    }
}
