package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.core.InvalidationFlags;
import dev.sixik.unigui.api.core.UIContext;
import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.event.*;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.layout.EdgeInsets;
import dev.sixik.unigui.api.layout.LayoutConstraints;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.widget.Visibility;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.api.widget.render.WidgetRender;
import dev.sixik.unigui.impl.text.TextEngine;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.ControlMetrics;
import dev.sixik.unigui.widgets.containers.HBox;
import dev.sixik.unigui.widgets.containers.LinearLayout;
import dev.sixik.unigui.widgets.containers.VBox;
import dev.sixik.unigui.widgets.containers.WrapPanel;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.feedback.OverlayLayer;
import dev.sixik.unigui.widgets.feedback.Popup;
import dev.sixik.unigui.xaml.XamlProperty;
import dev.sixik.unigui.xaml.XamlWidget;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;

@XamlWidget("DatePicker")
@AiDoc(
        summary = "Date selection control featuring an ISO date text field and an interactive calendar popup.",
        purpose = "Enables visual calendar picking and ISO string parsing for date values.",
        useWhen = {
                "Log or event filtering by calendar date.",
                "Birthday, expiration date, or schedule input forms."
        },
        criticalRules = {
                "Values are stored as java.time.LocalDate instances.",
                "Typing valid ISO-8601 strings in the field automatically updates the selected date."
        },
        related = {"TextField", "Popup", "LinearBox"})
@WikiPage(
        title = "<key:date.picker.title>",
        slug = "date-picker",
        category = "<key:core.widgets.interaction.category>",
        summary = "<key:date.picker.summary>",
        order = 230)
@WikiSection(
        title = "<key:date.picker.section.overview.title>",
        markdown = "<key:date.picker.section.overview.body>",
        order = 10)
@WikiExample(
        title = "<key:date.picker.example.basic.title>",
        code = "<key:date.picker.example.basic.code>",
        order = 10)
public final class DatePicker extends LinearLayout<DatePicker> {
    public static final String STYLE_TYPE = dev.sixik.unigui.api.style.StyleIds.Widget.DATE_PICKER;

    private static final float CALENDAR_WIDTH = 184.0f;
    private static final float DAY_CELL_WIDTH = 24.0f;
    private static final float DAY_CELL_HEIGHT = 20.0f;
    private static final float DAY_GAP = 2.0f;
    private static final float COMPACT_BUTTON_PADDING_X = 2.0f;
    private static final int WEEK_ROWS = 6;
    private static final float DAYS_PANEL_WIDTH = 7.0f * DAY_CELL_WIDTH + 6.0f * DAY_GAP;
    private static final float DAYS_PANEL_HEIGHT = WEEK_ROWS * DAY_CELL_HEIGHT + (WEEK_ROWS - 1.0f) * DAY_GAP;
    private static final float CALENDAR_PANEL_HEIGHT = 20.0f + 4.0f + 14.0f + 4.0f + DAYS_PANEL_HEIGHT;
    private static final WidgetRender COMPACT_CENTER_BUTTON_RENDERER = WidgetRender.of(Button.class, (draw, button) -> {
        if (button.text().isEmpty()) return;
        TextEngine.draw(draw.context(), button.richText(),
                button.layoutBounds().x(), button.layoutBounds().y(),
                button.layoutBounds().width(), button.layoutBounds().height(),
                Paint.fill(button.textColor()), draw.transform(),
                Alignment.CENTER, Alignment.CENTER);
    });

    private final DateField field = new DateField();
    private final Popup popup = new Popup();
    private final VBox calendarPanel = new VBox();
    private CalendarLabelRenderer labelRenderer;
    private final CenteredText monthLabel = new CenteredText(Part.MONTH, "");
    private final WrapPanel daysPanel = new WrapPanel();
    private OverlayLayer explicitOverlayLayer;
    private OverlayLayer attachedOverlayLayer;
    private LocalDate value = LocalDate.now();
    private YearMonth displayedMonth = YearMonth.from(value);
    private boolean syncing;

    public DatePicker() {
        super(Orientation.HORIZONTAL);
        themeEnabled(true);
        spacing(3.0f);

        Button previous = new Button("<");
        Button next = new Button(">");
        Button calendarButton = new Button("v");
        previous.layout(style -> style.size(ControlMetrics.CONTROL_HEIGHT, ControlMetrics.CONTROL_HEIGHT).flexGrow(0).flexShrink(0.0f));
        field.layout(style -> style.size(92.0f, ControlMetrics.CONTROL_HEIGHT).flexGrow(0).flexShrink(0.0f));
        next.layout(style -> style.size(ControlMetrics.CONTROL_HEIGHT, ControlMetrics.CONTROL_HEIGHT).flexGrow(0).flexShrink(0.0f));
        calendarButton.layout(style -> style.size(ControlMetrics.CONTROL_HEIGHT, ControlMetrics.CONTROL_HEIGHT).flexGrow(0).flexShrink(0.0f));

        // Квадратным кнопкам с одним символом обычный отступ не оставляет места под текст.
        previous.textPaddingX(COMPACT_BUTTON_PADDING_X);
        next.textPaddingX(COMPACT_BUTTON_PADDING_X);
        calendarButton.textPaddingX(COMPACT_BUTTON_PADDING_X);

        addPart(previous);
        addPart(field);
        addPart(next);
        addPart(calendarButton);

        previous.onClick(event -> setValue(value.minusDays(1L), true, true));
        next.onClick(event -> setValue(value.plusDays(1L), true, true));
        calendarButton.onClick(event -> togglePopup());
        field.onTextChanged(event -> {
            if (!syncing) syncFromText(false);
        });

        buildCalendarPanel();
        popup.anchor(calendarButton);
        popup.content(calendarPanel);
        popup.padding(EdgeInsets.all(5.0f));
        popup.closeOnOutsideClick(true);

        syncField();
        rebuildCalendar();
    }

    @WikiMethod(
            title = "<key:date.picker.method.value.title>",
            summary = "<key:date.picker.method.value.summary>")
    public LocalDate value() {
        return value;
    }

    @WikiMethod(
            title = "<key:date.picker.method.set_value.title>",
            summary = "<key:date.picker.method.set_value.summary>")
    public DatePicker value(LocalDate value) {
        setValue(value, false, true);
        return this;
    }

    @XamlProperty(value = "value", category = "Behavior", defaultValue = "today", description = "Selected date in ISO-8601 YYYY-MM-DD format.")
    @WikiMethod(
            title = "<key:date.picker.method.set_value_str.title>",
            summary = "<key:date.picker.method.set_value_str.summary>")
    public DatePicker value(String value) {
        LocalDate parsed = value == null || value.isBlank() ? LocalDate.now() : LocalDate.parse(value);
        setValue(parsed, false, true);
        return this;
    }

    @WikiMethod(
            title = "<key:date.picker.method.field.title>",
            summary = "<key:date.picker.method.field.summary>")
    public TextField field() {
        return field;
    }

    @WikiMethod(
            title = "<key:date.picker.method.popup.title>",
            summary = "<key:date.picker.method.popup.summary>")
    public Popup popup() {
        return popup;
    }

    @WikiMethod(
            title = "<key:date.picker.method.on_date_changed.title>",
            summary = "<key:date.picker.method.on_date_changed.summary>")
    public EventSubscription onDateChanged(EventListener<? super DateChangedEvent> listener) {
        return on(DateChangedEvent.TYPE, listener);
    }

    public OverlayLayer overlayLayer() {
        return explicitOverlayLayer != null ? explicitOverlayLayer : findTopmostOverlayLayer();
    }

    public DatePicker overlayLayer(OverlayLayer overlayLayer) {
        if (explicitOverlayLayer == overlayLayer) return this;
        detachPopup();
        explicitOverlayLayer = overlayLayer;
        syncPopupAttachment();
        return this;
    }

    @Override
    public void setParentInternal(Widget parent) {
        super.setParentInternal(parent);
        syncPopupAttachment();
    }

    @Override
    public void setUiContextInternal(UIContext uiContext) {
        super.setUiContextInternal(uiContext);
        syncPopupAttachment();
    }

    @Override
    public DatePicker enabled(boolean enabled) {
        super.enabled(enabled);
        if (!enabled) popup.close();
        return this;
    }

    @Override
    public DatePicker visibility(Visibility visibility) {
        super.visibility(visibility);
        if (!visible()) popup.close();
        return this;
    }

    @Override
    public void dispose() {
        detachPopup();
        popup.dispose();
        super.dispose();
    }

    private void togglePopup() {
        syncPopupAttachment();
        if (attachedOverlayLayer == null) return;
        popup.toggle();
    }

    private void syncPopupAttachment() {
        OverlayLayer target = overlayLayer();
        if (target == null) {
            detachPopup();
            return;
        }
        if (attachedOverlayLayer == target) return;
        detachPopup();
        attachedOverlayLayer = target;
        attachedOverlayLayer.addTransientOverlay(popup);
    }

    private void detachPopup() {
        if (attachedOverlayLayer != null) {
            popup.close();
            attachedOverlayLayer.removeOverlay(popup);
            attachedOverlayLayer = null;
        }
    }

    private OverlayLayer findTopmostOverlayLayer() {
        OverlayLayer result = null;
        Widget current = this;
        while (current != null) {
            if (current instanceof OverlayLayer layer) {
                result = layer;
            }
            current = current.parent();
        }
        return result;
    }

    private void syncField() {
        syncing = true;
        try {
            field.text(value.toString());
        } finally {
            syncing = false;
        }
    }

    private void syncFromText(boolean normalize) {
        String text = field.text();
        if (text.length() < 10) return;
        try {
            LocalDate parsed = LocalDate.parse(text);
            setValue(parsed, true, normalize);
        } catch (DateTimeParseException ignored) {
            if (normalize) syncField();
        }
    }

    private void setValue(LocalDate value, boolean emitChange, boolean syncField) {
        LocalDate normalized = value == null ? LocalDate.now() : value;
        if (this.value.equals(normalized)) {
            YearMonth normalizedMonth = YearMonth.from(normalized);
            if (!displayedMonth.equals(normalizedMonth)) {
                displayedMonth = normalizedMonth;
                rebuildCalendar();
                invalidate(InvalidationFlags.VISUAL);
            }
            if (syncField) {
                syncField();
            }
            return;
        }

        LocalDate oldValue = this.value;
        this.value = normalized;
        this.displayedMonth = YearMonth.from(this.value);
        if (syncField) {
            syncField();
        }
        rebuildCalendar();
        invalidate(InvalidationFlags.VISUAL);
        if (emitChange) {
            dispatchDateChanged(oldValue, this.value);
        }
    }

    private DateChangedEvent dispatchDateChanged(LocalDate oldValue, LocalDate newValue) {
        DateChangedEvent event = new DateChangedEvent(this, oldValue, newValue);
        UIContext context = uiContext();
        if (context == null) {
            emit(event);
        } else {
            context.routedEvents().dispatch(event);
        }
        return event;
    }

    public enum Part { MONTH, WEEKDAY }

    @FunctionalInterface
    public interface CalendarLabelRenderer {
        void render(DrawScope draw, DatePicker picker, Part part, String text, RectView bounds);
    }

    /** Draws only the month and weekday captions inside the popup. */
    public DatePicker labelRenderer(CalendarLabelRenderer renderer) {
        if (labelRenderer == renderer) return this;
        labelRenderer = renderer;
        for (Widget group : calendarPanel.children()) {
            for (Widget label : group.children()) {
                if (label instanceof CenteredText) label.invalidate(InvalidationFlags.VISUAL);
            }
        }
        popup.invalidate(InvalidationFlags.VISUAL);
        return this;
    }

    private void buildCalendarPanel() {
        calendarPanel.spacing(4.0f);
        calendarPanel.layout(style -> style.size(CALENDAR_WIDTH, CALENDAR_PANEL_HEIGHT).flexGrow(0).flexShrink(0.0f));

        Button previousMonth = new Button("<");
        Button nextMonth = new Button(">");
        previousMonth.layout(style -> style.size(24.0f, 20.0f).flexGrow(0).flexShrink(0.0f));
        nextMonth.layout(style -> style.size(24.0f, 20.0f).flexGrow(0).flexShrink(0.0f));
        monthLabel.layout(style -> style.size(LayoutConstraints.AUTO, 20.0f).flexGrow(1).flexShrink(1.0f));
        previousMonth.onClick(event -> {
            displayedMonth = displayedMonth.minusMonths(1L);
            rebuildCalendar();
        });
        nextMonth.onClick(event -> {
            displayedMonth = displayedMonth.plusMonths(1L);
            rebuildCalendar();
        });

        HBox calendarHeader = new HBox();
        calendarHeader.spacing(4.0f);
        calendarHeader.layout(style -> style.flexGrow(0).flexShrink(0.0f));
        calendarHeader.addChild(previousMonth);
        calendarHeader.addChild(monthLabel);
        calendarHeader.addChild(nextMonth);

        HBox week = new HBox();
        week.spacing(2.0f);
        week.layout(style -> style.flexGrow(0).flexShrink(0.0f));
        for (String day : List.of("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su")) {
            CenteredText label = new CenteredText(Part.WEEKDAY, day);
            label.layout(style -> style.size(DAY_CELL_WIDTH, 14.0f).flexGrow(0).flexShrink(0.0f));
            week.addChild(label);
        }

        daysPanel.spacing(2.0f);
        daysPanel.lineSpacing(2.0f);
        daysPanel.layout(style -> style.size(DAYS_PANEL_WIDTH, DAYS_PANEL_HEIGHT).flexGrow(0).flexShrink(0.0f));

        calendarPanel.addChild(calendarHeader);
        calendarPanel.addChild(week);
        calendarPanel.addChild(daysPanel);
    }

    private void rebuildCalendar() {
        monthLabel.text(displayedMonth.toString());
        daysPanel.clearChildren();

        LocalDate first = displayedMonth.atDay(1);
        int leading = first.getDayOfWeek().getValue() - DayOfWeek.MONDAY.getValue();
        for (int i = 0; i < leading; i++) {
            Label empty = new Label("");
            empty.layout(style -> style.size(DAY_CELL_WIDTH, DAY_CELL_HEIGHT).flexGrow(0).flexShrink(0.0f));
            daysPanel.addChild(empty);
        }

        for (int day = 1; day <= displayedMonth.lengthOfMonth(); day++) {
            LocalDate date = displayedMonth.atDay(day);
            ToggleButton button = new ToggleButton(Integer.toString(day));
            button.renderer(COMPACT_CENTER_BUTTON_RENDERER);
            button.layout(style -> style.size(DAY_CELL_WIDTH, DAY_CELL_HEIGHT).flexGrow(0).flexShrink(0.0f));
            button.silentChecked(date.equals(value));
            button.onClick(event -> {
                setValue(date, true, true);
                popup.close();
            });
            daysPanel.addChild(button);
        }
        invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
    }

    private final class DateField extends TextField {
        private DateField() {
            placeholder("YYYY-MM-DD");
            maxLength(10);
        }

        private static boolean isAllowed(int codePoint) {
            return (codePoint >= '0' && codePoint <= '9') || codePoint == '-';
        }

        @Override
        protected String styleType() {
            return TextField.STYLE_TYPE;
        }

        @Override
        public void handle(Event event) {
            if (event instanceof TextInputEvent input && !isAllowed(input.codePoint())) {
                event.cancel();
                return;
            }
            super.handle(event);
            if (event instanceof FocusLostEvent) {
                syncFromText(true);
            }
        }

        @Override
        protected void renderTextContent(DrawScope draw,
                                         float viewportX,
                                         float viewportY,
                                         float viewportWidth,
                                         float viewportHeight,
                                         float textY,
                                         float textHeight) {
            String visibleText = displayText();
            RichText line = richText(visibleText);
            boolean showingPlaceholder = isShowingPlaceholder();
            float scroll = horizontalScrollPixels();
            float textOffset = Math.max(0.0f, viewportWidth - measuredTextWidth()) * 0.5f;
            draw.pushTextClip(viewportX, viewportY, viewportWidth, viewportHeight);
            try {
                if (focused() && hasSelection() && !showingPlaceholder) {
                    float selectionX = viewportX + textOffset + prefixWidth(selectionStart()) - scroll;
                    float selectionWidth = Math.max(1.0f,
                            prefixWidth(selectionEnd()) - prefixWidth(selectionStart()));
                    draw.rect(selectionX,
                            viewportY,
                            selectionWidth,
                            viewportHeight,
                            Paint.fill(caretColor()));
                }

                if (line != null && !line.isEmpty()) {
                    TextEngine.drawInline(draw,
                            line,
                            viewportX + textOffset - scroll,
                            textY,
                            Math.max(viewportWidth, measuredTextWidth()),
                            textHeight,
                            Paint.fill(showingPlaceholder ? placeholderColor() : textColor()));
                }

                if (focused()) {
                    float caretX = viewportX + textOffset + prefixWidth(cursorIndex()) - scroll;
                    draw.rect(caretX,
                            viewportY,
                            1.0f,
                            viewportHeight,
                            Paint.fill(caretColor()));
                }
            } finally {
                draw.popClip();
            }
        }

        @Override
        protected String sanitizeTextInput(String text) {
            StringBuilder builder = new StringBuilder(text.length());
            text.codePoints()
                    .filter(DateField::isAllowed)
                    .limit(10)
                    .forEach(builder::appendCodePoint);
            return builder.toString();
        }
    }

    private final class CenteredText extends WidgetBase {
        private final MutableColor color = new MutableColor(1.0f, 1.0f, 1.0f, 1.0f);
        private String text;

        private final Part part;

        private CenteredText(Part part, String text) {
            this.part = part;
            this.text = text == null ? "" : text;
            color.onChanged(() -> invalidate(InvalidationFlags.VISUAL));
        }

        private void text(String text) {
            String normalized = text == null ? "" : text;
            if (this.text.equals(normalized)) return;
            this.text = normalized;
            invalidate(InvalidationFlags.LAYOUT | InvalidationFlags.VISUAL);
        }

        @Override
        public void measure(LayoutContext context) {
            if (visibility() == Visibility.COLLAPSED) {
                setDesiredSize(0.0f, 0.0f);
                return;
            }
            setDesiredSize(resolveDesiredSize(context,
                    TextEngine.measureLineWidth(text),
                    TextEngine.LINE_HEIGHT));
        }

        @Override
        protected void paintContent(DrawScope draw) {
            if (labelRenderer != null) {
                labelRenderer.render(draw, DatePicker.this, part, text, layoutBounds());
                return;
            }
            if (text.isEmpty()) return;
            TextEngine.draw(draw.context(), RichText.resolve(text),
                    layoutBounds().x(), layoutBounds().y(), layoutBounds().width(), layoutBounds().height(),
                    Paint.fill(color), draw.transform(),
                    Alignment.CENTER, Alignment.CENTER);
        }
    }
}