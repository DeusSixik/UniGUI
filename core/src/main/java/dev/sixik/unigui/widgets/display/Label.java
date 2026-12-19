package dev.sixik.unigui.widgets.display;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.Event;
import dev.sixik.unigui.api.event.EventPhase;
import dev.sixik.unigui.api.event.PointerPressedEvent;
import dev.sixik.unigui.api.input.PointerButton;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextOverflowMode;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.xaml.XamlWidget;

/**
 * Short caption text, optionally associated with a focusable control.
 *
 * <p>{@link Text} is generic display text. Label adds the form-caption role:
 * when {@link #focusTarget(Widget)} is set, primary click requests focus for
 * that control.</p>
 */
@AiDoc(
        summary = "Text caption widget associated with an interactive focus target control or form input.",
        purpose = "Displays accessible text captions that automatically delegate clicks to focus the target control.",
        useWhen = {
                "Form field captions (e.g. labeling TextField, Checkbox, Slider).",
                "Accessible UI layouts where clicking the label should activate the control."
        },
        criticalRules = {
                "focusTarget determines which widget receives focus when clicked.",
                "Supports text wrapping and alignment within available bounds."
        },
        related = {"TextWidget", "TextField", "Checkbox", "Slider"})
@WikiPage(
        title = "<key:label.title>",
        slug = "label",
        category = "<key:core.widgets.display.category>",
        summary = "<key:label.summary>",
        order = 20)
@WikiSection(
        title = "<key:label.section.overview.title>",
        markdown = "<key:label.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:label.example.basic.title>",
        code = "<key:label.example.basic.code>",
        order = 10)
@XamlWidget("Label")
public final class Label extends TextWidget {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.LABEL;

    private Widget focusTarget;

    public Label() {
        noWrap();
    }

    public Label(String text) {
        super(text);
        noWrap();
    }

    public Label(RichText text) {
        richText(text);
        noWrap();
    }

    public Widget focusTarget() {
        return focusTarget;
    }

    @WikiMethod(
            title = "<key:label.method.focus_target.title>",
            summary = "<key:label.method.focus_target.summary>")
    public Label focusTarget(Widget focusTarget) {
        if (this.focusTarget == focusTarget) return this;
        this.focusTarget = focusTarget;
        return this;
    }

    @WikiMethod(
            title = "<key:label.method.labeled_control.title>",
            summary = "<key:label.method.labeled_control.summary>")
    public Label labeledControl(Widget control) {
        return focusTarget(control);
    }

    @Override
    public Label text(String text) {
        super.text(text);
        return this;
    }

    @Override
    public Label richText(RichText richText) {
        super.richText(richText);
        return this;
    }

    @Override
    @WikiMethod(
            title = "<key:label.method.color.title>",
            summary = "<key:label.method.color.summary>")
    public Label color(ColorView color) {
        super.color(color);
        return this;
    }

    @Override
    @WikiMethod(
            title = "<key:label.method.text_alignment.title>",
            summary = "<key:label.method.text_alignment.summary>")
    public Label textAlignment(Alignment alignment) {
        super.textAlignment(alignment);
        return this;
    }

    @Override
    @WikiMethod(
            title = "<key:label.method.wrap.title>",
            summary = "<key:label.method.wrap.summary>")
    public Label wrap(boolean wrap) {
        super.wrap(wrap);
        return this;
    }

    @Override
    public Label overflowMode(TextOverflowMode overflowMode) {
        super.overflowMode(overflowMode);
        return this;
    }

    @Override
    public void handle(Event event) {
        super.handle(event);
        if (event.isCancelled()) return;
        if (event instanceof PointerPressedEvent pointer
                && pointer.phase() == EventPhase.TARGET
                && pointer.button() == PointerButton.PRIMARY
                && focusTarget != null
                && focusTarget.focusable()
                && focusTarget.enabled()
                && focusTarget.visible()
                && uiContext() != null) {
            uiContext().focusManager().requestFocus(focusTarget);
            event.cancel();
        }
    }
}