package dev.sixik.unigui.widgets.graph.node;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;
import dev.sixik.unigui.api.layout.Alignment;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.graph.NodeGraphItem;

import java.util.List;

/**
 * Крупный знак посреди ноды без шапки: так Blueprint показывает операторы вроде «+» и «AND».
 *
 * <p>Ставится первым модулем вместо {@link HeaderModule}: сам занимает только отступ сверху, а знак рисует на всю высоту
 * ноды между полями входов и выходным пином.</p>
 */
@AiDoc(
        summary = "Large operator sign drawn across a header-less node, like Blueprint compact nodes.",
        purpose = "Keeps small pure operators (add, compare, and) readable without a title bar.",
        useWhen = {"Use it as the first module instead of HeaderModule for pure operators with unlabeled pins."},
        criticalRules = {"Add it first; the rows below must leave the space before the output pin free."},
        related = {"HeaderModule", "PortRowModule", "NodeModule"})
@WikiPage(title = "CompactTitleModule", slug = "compact-title-module", category = "<key:graph.category>", summary = "<key:compact.title.module.summary>")
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:compact.title.module.overview>", order = 10)
public class CompactTitleModule implements NodeModule {
    /**
     * Id модуля.
     */
    public static final String ID = "compact";

    private static final float TOP = 6.0f;
    private static final float GAP = 8.0f;
    private static final float PIN_SIDE = 8.0f;

    private final Label sign;
    private NodeGraphItem item;

    /**
     * @param text знак или короткое слово
     * @param size размер текста в единицах холста
     */
    public CompactTitleModule(String text, float size) {
        sign = new Label(text == null ? "" : text);
        sign.richText(sign.richText().withTextStyle(size, null, null));
        sign.textAlignment(Alignment.CENTER);
        sign.color(new MutableColor(0.78f, 0.79f, 0.80f, 0.85f));
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public boolean visibleWhenCollapsed() {
        return true;
    }

    @Override
    public List<Widget> widgets() {
        return List.of(sign);
    }

    @Override
    public void attach(NodeGraphItem item) {
        this.item = item;
    }

    @Override
    public void detach(NodeGraphItem item) {
        this.item = null;
    }

    /**
     * Ширина самой широкой строки пинов: знак встаёт справа от полей входов.
     */
    private float rows(NodeLayoutContext context) {
        float widest = 0.0f;
        if (item == null) return widest;
        for (NodeModule module : item.modules()) {
            if (module != this) widest = Math.max(widest, module.measureWidth(context));
        }
        return widest;
    }

    @Override
    public float measureWidth(NodeLayoutContext context) {
        return rows(context) + context.preferredWidth(sign) + GAP * 2.0f + context.style().pinInset();
    }

    @Override
    public float measureHeight(NodeLayoutContext context, float width) {
        return TOP;
    }

    @Override
    public void arrange(NodeLayoutContext context, float x, float y, float width, float height) {
        float signWidth = context.preferredWidth(sign);
        float signHeight = context.preferredHeight(sign);
        float left = rows(context);
        float right = width - context.style().pinInset() - PIN_SIDE;
        float center = Math.max(left + signWidth * 0.5f, (left + right) * 0.5f);
        float full = item == null ? height : item.arrangedHeight();
        context.place(sign, x + center - signWidth * 0.5f, y + (full - signHeight) * 0.5f, signWidth, signHeight);
    }
}
