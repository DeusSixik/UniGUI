package dev.sixik.unigui.widgets.graph;

import dev.sixik.unigui.api.docs.AiDoc;
import dev.sixik.unigui.api.docs.WikiPage;
import dev.sixik.unigui.api.docs.WikiSection;

/**
 * Схема управления графом мышью: что делают кнопки и колесо на холсте.
 */
@AiDoc(summary = "Mouse control scheme of a node graph: CLASSIC (wheel pans, middle button pans) or UNREAL (Blueprint editor behavior).")
@WikiPage(title = "NodeGraphControls", slug = "node-graph-controls", category = "<key:graph.category>", summary = "<key:node.graph.controls.summary>")
@WikiSection(title = "<key:wiki.section.overview.title>", markdown = "<key:node.graph.controls.overview>", order = 10)
public enum NodeGraphControls {
    /**
     * Колесо прокручивает холст, с Ctrl меняет масштаб; панорама средней кнопкой; правая кнопка сразу открывает меню.
     */
    CLASSIC,
    /**
     * Как в редакторе Blueprint: рамка левой кнопкой (Shift добавляет, Ctrl переключает), панорама правой кнопкой, меню
     * по правому клику без движения, масштаб колесом ступенями, Alt+клик рвёт провода, Ctrl+перетаскивание пина
     * переносит их, провод можно тянуть и от входа, регионы выделяются вместе с нодами и тянутся за любой край.
     */
    UNREAL
}
