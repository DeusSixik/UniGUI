/**
 * Public V2 layout contracts.
 *
 * <p>New code should configure widgets via {@code widget.layout(style -> ...)}.
 * Legacy helpers {@code preferredSize}, {@code minSize}, {@code maxSize},
 * {@code margin}, {@code align}, and {@code grow} remain supported as narrow
 * convenience methods and do not replace the remaining V2 layout properties.</p>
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
