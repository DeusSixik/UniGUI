package dev.sixik.unigui.widgets.interaction;

import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiExample;
import dev.sixik.unigui.api.docs.WikiMethod;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiParameter;
import dev.sixik.unigui.api.docs.WikiReturn;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Вид токена для подсветки в {@link CodeEditor}.
 *
 * <p>Обычно токен несёт только вид ({@link TokenKind}): цвет берёт тема редактора ({@link CodeTheme}), поэтому
 * смена темы не требует правки токенизатора. Явный цвет ({@link #color(ColorView)}) важнее темы и остаётся для
 * совместимости и особых случаев.</p>
 */
@AiDoc(
        summary = "Visual styling descriptor for syntax tokens including foreground color.",
        purpose = "Carries visual attributes like text color for rendered syntax tokens.",
        useWhen = {
                "Defining color schemes and syntax themes for CodeTokenizer."
        },
        criticalRules = {
                "Uses ColorView for color representation."
        },
        related = {"CodeToken", "CodeTokenizer"})
@WikiPage(
        title = "<key:token.style.title>",
        slug = "token-style",
        category = "<key:core.widgets.interaction.support.category>",
        summary = "<key:token.style.summary>",
        order = 320)
@WikiSection(
        title = "<key:token.style.section.overview.title>",
        markdown = "<key:token.style.section.overview.body>",
        order = 10)
public record TokenStyle(String kind, ColorView color) {
    /** Токен без вида и цвета: рисуется цветом текста. */
    public static final TokenStyle NONE = new TokenStyle(null, null);
    public static final TokenStyle KEYWORD = of(TokenKind.KEYWORD);
    public static final TokenStyle STRING = of(TokenKind.STRING);
    public static final TokenStyle NUMBER = of(TokenKind.NUMBER);
    public static final TokenStyle COMMENT = of(TokenKind.COMMENT);
    public static final TokenStyle CONSTANT = of(TokenKind.CONSTANT);
    public static final TokenStyle OPERATOR = of(TokenKind.OPERATOR);
    public static final TokenStyle PUNCTUATION = of(TokenKind.PUNCTUATION);
    public static final TokenStyle TAG = of(TokenKind.TAG);
    public static final TokenStyle ATTRIBUTE = of(TokenKind.ATTRIBUTE);
    public static final TokenStyle PROPERTY = of(TokenKind.PROPERTY);
    public static final TokenStyle ENTITY = of(TokenKind.ENTITY);
    public static final TokenStyle TYPE = of(TokenKind.TYPE);
    public static final TokenStyle FUNCTION = of(TokenKind.FUNCTION);

    public TokenStyle {
        kind = kind == null || kind.isBlank() ? null : kind.trim();
        color = color == null ? null : new SnapshotColor(color.r(), color.g(), color.b(), color.a());
    }

    /**
     * Стиль с явным цветом и без вида.
     *
     * @param color цвет токена или {@code null}
     */
    public TokenStyle(ColorView color) {
        this(null, color);
    }

    /**
     * @param color явный цвет токена
     * @return стиль, который рисуется этим цветом при любой теме
     */
    public static TokenStyle color(ColorView color) {
        return new TokenStyle(null, color);
    }

    /**
     * @param kind вид токена, например {@link TokenKind#KEYWORD} или собственный {@code "keyword.control"}
     * @return стиль, цвет которого задаёт тема
     */
    public static TokenStyle of(String kind) {
        return new TokenStyle(kind, null);
    }

    /** @return задан ли явный видимый цвет */
    public boolean hasColor() {
        return color != null && color.a() > 0.0f;
    }

    /** @return задан ли вид токена */
    public boolean hasKind() {
        return kind != null;
    }

    private record SnapshotColor(float r, float g, float b, float a) implements ColorView {
    }
}
