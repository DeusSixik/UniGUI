package dev.sixik.unigui.api.style;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiLink;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

import java.util.Collection;

/**
 * Style source for a widget tree.
 *
 * <p>{@code Theme} answers which {@link Style} should be used for a given widget type.
 * A simple {@link MutableTheme} acts as a {@code widgetType -> Style} map, while
 * {@link StylePack} adds selectors, style ids, classes, renderer ids, and animation presets.</p>
 *
 * @see StyleIds.Widget
 * @see MutableTheme
 * @see StylePack
 */
@AiDoc(
        summary = "Root interface providing styles and design tokens for a widget tree.",
        purpose = "Supplies a `Style` for each widget type and optional `ThemeTokens` as a fallback baseline.",
        useWhen = {
                "Install a `MutableTheme` or `StylePack` on `UIContext.theme(...)`.",
                "Create a token-only theme via `Theme.fromTokens(ThemeTokens)`."
        },
        criticalRules = {
                "Return `Style.EMPTY` or a fallback style rather than null from `styleFor(String)`.",
                "`version()` must change whenever underlying styles or tokens change so widget caches invalidate."
        },
        related = {"MutableTheme", "StylePack", "ThemeTokens", "Style"})
@WikiPage(
        title = "Theme",
        slug = "theme",
        category = "<key:core.styling.category>",
        summary = "<key:theme.summary>",
        order = 5)
@WikiSection(title = "<key:theme.section.overview.title>", markdown = "<key:theme.section.overview.body>", order = 10)
@WikiLink(label = "StylePack", target = "page:style-pack")
@WikiLink(label = "ThemeTokens", target = "page:theme-tokens")
@WikiLink(label = "Style", target = "page:style")
public interface Theme {
    /**
     * Wildcard key for a fallback style applicable to any widget type.
     */
    String WILDCARD = "*";

    /**
     * Empty theme: every widget type receives {@link Style#EMPTY}.
     */
    Theme EMPTY = widgetType -> Style.EMPTY;

    /**
     * Creates a token-only theme. Type rules remain empty, so all values come from token fallback.
     *
     * @param tokens design token snapshot
     * @return theme backed by the specified tokens
     */
    static Theme fromTokens(ThemeTokens tokens) {
        return new MutableTheme().tokens(tokens);
    }

    /**
     * Returns the immutable snapshot of theme design tokens.
     *
     * @return tokens or {@link ThemeTokens#EMPTY} if the theme provides none
     */
    default ThemeTokens tokens() {
        return ThemeTokens.EMPTY;
    }

    /**
     * Returns the theme version for style lookup caching.
     *
     * @return version of the theme and its contained styles
     */
    default long version() {
        return 0L;
    }

    /**
     * Returns the style for a widget type.
     *
     * @param widgetType widget type id, usually from {@link StyleIds.Widget}
     * @return style for the widget type or the fallback style
     */
    Style styleFor(String widgetType);

    /**
     * Returns the style for a concrete widget, taking its style id and classes into account.
     *
     * <p>Themes without selectors ignore the id and classes and resolve by type only.</p>
     *
     * @param widgetType   widget type id, usually from {@link StyleIds.Widget}
     * @param styleId      explicit widget style id or an empty string
     * @param styleClasses widget style classes
     * @return style for the widget or the fallback style
     */
    default Style styleFor(String widgetType, String styleId, Collection<String> styleClasses) {
        return styleFor(widgetType);
    }
}
