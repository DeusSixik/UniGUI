package dev.sixik.unigui.api.style;

import java.util.List;

/**
 * Canonical string ids for declarative {@link StylePack} animations.
 *
 * <p>These ids are used in {@link StylePropertyTween#propertyName()} and
 * {@link StyleDefinition#eventAnimation(String, String)}. Prefer these constants over
 * hand-typing raw strings like {@code "scale"} or {@code "onClick"}.</p>
 */
public final class StyleAnimationIds {
    private StyleAnimationIds() {
    }

    /**
     * Event ids to which a {@link StylePack} can bind an animation preset.
     */
    public static final class Event {
        public static final String ON_CLICK = "onClick";
        public static final String ON_FOCUS = "onFocus";
        public static final String ON_BLUR = "onBlur";
        public static final String ON_HOVER = "onHover";
        public static final String ON_HOVER_ENTER = "onHoverEnter";
        public static final String ON_HOVER_EXIT = "onHoverExit";
        public static final String ON_PRESS = "onPress";
        public static final String ON_RELEASE = "onRelease";
        public static final String ON_VALUE_CHANGED = "onValueChanged";
        public static final String ON_CHECKED_CHANGED = "onCheckedChanged";
        public static final String ON_STATE_CHANGED = "onStateChanged";
        public static final String ON_TEXT_CHANGED = "onTextChanged";
        public static final String ON_SELECTION_CHANGED = "onSelectionChanged";
        public static final String ON_SUBMIT = "onSubmit";
        public static final String ON_SEARCH_CHANGED = "onSearchChanged";
        public static final String ON_SEARCH_SUBMITTED = "onSearchSubmitted";
        public static final String ON_ERROR = "onError";

        /**
         * Baseline event set relevant to nearly all focusable/hoverable widgets.
         */
        public static final List<String> COMMON_WIDGET = List.of(
                ON_FOCUS,
                ON_BLUR,
                ON_HOVER,
                ON_HOVER_ENTER,
                ON_HOVER_EXIT,
                ON_PRESS,
                ON_RELEASE);

        /**
         * Events for standard clickable buttons.
         */
        public static final List<String> BUTTON = List.of(
                ON_CLICK,
                ON_FOCUS,
                ON_BLUR,
                ON_HOVER,
                ON_HOVER_ENTER,
                ON_HOVER_EXIT,
                ON_PRESS,
                ON_RELEASE);

        /**
         * Events for editable text input fields.
         */
        public static final List<String> TEXT_INPUT = List.of(
                ON_TEXT_CHANGED,
                ON_FOCUS,
                ON_BLUR,
                ON_HOVER,
                ON_HOVER_ENTER,
                ON_HOVER_EXIT);

        /**
         * Events for checked controls: ToggleButton, Checkbox, RadioButton, ToggleSwitch.
         */
        public static final List<String> CHECKED_CONTROL = List.of(
                ON_CLICK,
                ON_CHECKED_CHANGED,
                ON_STATE_CHANGED,
                ON_FOCUS,
                ON_BLUR,
                ON_HOVER,
                ON_HOVER_ENTER,
                ON_HOVER_EXIT,
                ON_PRESS,
                ON_RELEASE);

        /**
         * Events for search fields.
         */
        public static final List<String> SEARCH_FIELD = List.of(
                ON_SEARCH_CHANGED,
                ON_SEARCH_SUBMITTED,
                ON_TEXT_CHANGED,
                ON_SUBMIT,
                ON_FOCUS,
                ON_BLUR,
                ON_HOVER,
                ON_HOVER_ENTER,
                ON_HOVER_EXIT);

        /**
         * Events for value-based controls: Slider, ScrollBar, ProgressBar/NumberField.
         */
        public static final List<String> VALUE_CONTROL = List.of(
                ON_VALUE_CHANGED,
                ON_FOCUS,
                ON_BLUR,
                ON_HOVER,
                ON_HOVER_ENTER,
                ON_HOVER_EXIT,
                ON_PRESS,
                ON_RELEASE);

        private Event() {
        }
    }

    /**
     * Property ids that can serve as targets in {@link StylePropertyTween}.
     */
    public static final class Property {
        public static final String POSITION_X = "position.x";
        public static final String POSITION_Y = "position.y";
        public static final String SCALE = "scale";
        public static final String SCALE_X = "scale.x";
        public static final String SCALE_Y = "scale.y";
        public static final String ROTATION_DEGREES = "rotationDegrees";
        public static final String OPACITY = "opacity";

        public static final String BACKGROUND_COLOR = "backgroundColor";
        public static final String BACKGROUND_TEXTURE_TINT = "backgroundTextureTint";
        public static final String BORDER_COLOR = "borderColor";
        public static final String BORDER_WIDTH = "borderWidth";
        public static final String RADIUS = "radius";

        public static final String TEXT_COLOR = "textColor";
        public static final String PLACEHOLDER_COLOR = "placeholderColor";
        public static final String CARET_COLOR = "caretColor";

        public static final String ACCENT_COLOR = "accentColor";
        public static final String TRACK_COLOR = "trackColor";
        public static final String THUMB_COLOR = "thumbColor";
        public static final String VALUE = "value";
        public static final String PROGRESS = "progress";

        public static final String TEXTURE = "texture";
        public static final String TEXTURE_TINT = "textureTint";

        /**
         * Transform and visibility properties available to all {@code WidgetBase} subclasses.
         */
        public static final List<String> COMMON_WIDGET = List.of(
                POSITION_X,
                POSITION_Y,
                SCALE,
                SCALE_X,
                SCALE_Y,
                ROTATION_DEGREES,
                OPACITY);

        /**
         * Visual surface properties for {@code Box} and subclasses.
         */
        public static final List<String> BOX = List.of(
                BACKGROUND_COLOR,
                BACKGROUND_TEXTURE_TINT,
                BORDER_COLOR,
                BORDER_WIDTH,
                RADIUS,
                OPACITY,
                SCALE,
                ROTATION_DEGREES);

        /**
         * Button-like widgets: Button, ToggleButton, Checkbox, RadioButton, ToggleSwitch.
         */
        public static final List<String> BUTTON = List.of(
                TEXT_COLOR,
                BACKGROUND_COLOR,
                BORDER_COLOR,
                BORDER_WIDTH,
                RADIUS,
                OPACITY,
                SCALE,
                ROTATION_DEGREES);

        /**
         * Single-line text input fields.
         */
        public static final List<String> TEXT_INPUT = List.of(
                TEXT_COLOR,
                PLACEHOLDER_COLOR,
                CARET_COLOR,
                BACKGROUND_COLOR,
                BORDER_COLOR,
                BORDER_WIDTH,
                RADIUS,
                OPACITY,
                SCALE);

        /**
         * Value-based controls.
         */
        public static final List<String> VALUE_CONTROL = List.of(
                VALUE,
                TRACK_COLOR,
                ACCENT_COLOR,
                THUMB_COLOR,
                OPACITY,
                SCALE);

        /**
         * Texture widgets.
         */
        public static final List<String> TEXTURE_WIDGET = List.of(
                TEXTURE,
                TEXTURE_TINT,
                RADIUS,
                OPACITY,
                SCALE,
                ROTATION_DEGREES);

        private Property() {
        }
    }
}