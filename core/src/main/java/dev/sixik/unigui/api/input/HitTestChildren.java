package dev.sixik.unigui.api.input;

import dev.sixik.unigui.api.widget.Widget;

import java.util.List;

/**
 * Supplies candidates in actual paint order when a container clips or selects its children.
 * Coordinates are in the parent's layout space after undoing its transform.
 * Pointer capture still uses the full parent chain for coordinate conversion.
 */
public interface HitTestChildren {
    List<Widget> hitTestChildren(float x, float y);
}
