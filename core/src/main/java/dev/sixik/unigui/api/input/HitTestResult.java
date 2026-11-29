package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.widget.Widget;

import java.util.Objects;

public record HitTestResult(Widget widget, float rootX, float rootY, float localX, float localY) {
    public HitTestResult(Widget widget, float rootX, float rootY, float localX, float localY) {
        this.widget = Objects.requireNonNull(widget, "widget");
        this.rootX = rootX;
        this.rootY = rootY;
        this.localX = localX;
        this.localY = localY;
    }
}
