/**
 * Public layout contracts for widget measurement, positioning, and container rules.
 *
 * <p>New code should configure widgets via {@code widget.layout(style -> ...)}.
 * The older {@code LayoutConstraints} and widget helper methods remain available for
 * existing integrations.</p>
 *
 * <pre>{@code
 * VBox content = new VBox();
 * content.layout(style -> style
 *         .padding(8.0f)
 *         .gap(6.0f)
 *         .overflowY(Overflow.AUTO));
 *
 * Button action = new Button("Action");
 * action.layout(style -> style
 *         .widthPercent(100.0f)
 *         .minHeight(22.0f)
 *         .flex(1.0f, 1.0f, SizeValue.auto()));
 * }</pre>
 */
package dev.sixik.unigui.api.layout;
