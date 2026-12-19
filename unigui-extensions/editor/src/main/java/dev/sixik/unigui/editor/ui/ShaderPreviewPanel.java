package dev.sixik.unigui.editor.ui;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.shaders.ShaderDrawOptions;
import dev.sixik.unigui.api.render.shaders.ShaderHandle;
import dev.sixik.unigui.api.render.shaders.ShaderSource;
import dev.sixik.unigui.api.render.shaders.ShaderUniforms;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.editor.EditorContext;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.EditorStyles;
import dev.sixik.unigui.editorkit.EditorWorkspace;
import dev.sixik.unigui.widgets.containers.LinearBox;
import dev.sixik.unigui.widgets.core.Orientation;
import dev.sixik.unigui.widgets.display.CanvasWidget;
import dev.sixik.unigui.widgets.display.Label;
import dev.sixik.unigui.widgets.interaction.CodeEditor;
import dev.sixik.unigui.xaml.UiNode;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.edit.SessionChange;
import dev.sixik.unigui.xaml.pack.PackShaders;
import dev.sixik.unigui.xaml.shader.*;

import java.util.List;

/**
 * Предпросмотр графа шейдера и его код. Шейдер собирается заново на каждую правку прямо из текста документа, ещё не
 * сохранённого: рендер узнаёт новую версию по содержимому, поэтому сбрасывать кэш программ не нужно. Параметры
 * получают значения по умолчанию.
 *
 * <p>Цель {@code ui.background} показывается прямоугольником виджета поверх шахматки, чтобы была видна прозрачность.
 * Граф с ошибкой рисует цвет {@code Fallback}, если он задан, как и в игре. Идентификаторы
 * {@code shader.preview.view}, {@code shader.preview.status} и {@code shader.preview.code} стабильны для тестов.</p>
 */
final class ShaderPreviewPanel extends SessionPanel {
    /**
     * Идентификатор панели.
     */
    static final String ID = "shaderPreview";

    private static final MutableColor LIGHT = MutableColor.rgba255(70, 70, 70, 255);
    private static final MutableColor DARK = MutableColor.rgba255(46, 46, 46, 255);

    private final CanvasWidget canvas = new CanvasWidget();
    private final Label status = new Label("");
    private final CodeEditor code = new CodeEditor("");
    private ShaderHandle shader;
    private ShaderUniforms uniforms = ShaderUniforms.empty();
    private GeneratedShader generated;
    private boolean animated;

    private static Integer fallback(UiNode root) {
        String text = ShaderGraphEdits.setting(root, "Fallback").orElse("").trim();
        if (text.isEmpty()) return null;
        try {
            return ShaderGraphDocument.color(text);
        } catch (RuntimeException wrong) {
            return null;
        }
    }

    /**
     * Значения параметров по умолчанию юниформами: так их задаст виджет, у которого значение не указано.
     */
    static ShaderUniforms uniforms(List<ShaderParameter> parameters) {
        return PackShaders.defaults(parameters);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String title() {
        return "Preview";
    }

    @Override
    public dev.sixik.unigui.api.render.UiIcon icon() {
        return EditorIcons.VIEWPORT;
    }

    @Override
    public EditorWorkspace.Slot slot() {
        return EditorWorkspace.Slot.RIGHT;
    }

    @Override
    protected Widget build(EditorContext editorContext) {
        LinearBox root = new LinearBox(Orientation.VERTICAL) {
            @Override
            public void tick(FrameContext frame) {
                super.tick(frame);
                // После отрисовки бэкенд сбрасывает флаги. Запрашиваем следующий кадр во время обновления.
                if (animated) canvas.redraw();
            }
        };
        root.spacing(4.0f);
        root.layout(style -> style.sizePercent(100.0f, 100.0f).padding(6.0f));
        canvas.id("shader.preview.view");
        canvas.layout(style -> style.widthPercent(100.0f).height(180.0f).flexShrink(0.0f));
        canvas.onDraw(context -> paint(EditorStyles.scope(context, canvas)));
        status.id("shader.preview.status");
        status.layout(style -> style.flexShrink(0.0f));
        code.id("shader.preview.code");
        code.readOnly(true);
        code.language(dev.sixik.unigui.widgets.interaction.CodeLanguages.GLSL);
        code.layout(style -> style.widthPercent(100.0f).flexGrow(1.0f).flexShrink(1.0f).height(40.0f));
        root.addChild(canvas);
        root.addChild(status);
        root.addChild(code);
        root.applyQueuedMutations();
        EditorStyles.apply(root);
        return root;
    }

    @Override
    protected void bound(EditorSession next) {
        refresh();
    }

    @Override
    protected void changed(EditorSession current, SessionChange change) {
        if (change.kind() == SessionChange.Kind.DOCUMENT_CHANGED || change.kind() == SessionChange.Kind.REVERTED)
            refresh();
    }

    /**
     * Собирает шейдер из текущего документа.
     */
    void refresh() {
        UiNode root = session().map(session -> session.document().root()).orElse(null);
        shader = null;
        generated = null;
        animated = false;
        if (!ShaderGraphEdits.isShaderGraph(root)) {
            status.text(root == null ? "No document" : "Not a shader graph");
            code.text("");
            return;
        }
        String name = context().document().map(document -> document.title()).orElse("shader");
        ShaderGraphCompiler.Report report = ShaderGraphEdits.analyze(name, root);
        generated = report.shader();
        // UiBackgroundTarget объявляет Time только для подключённого входа.
        animated = generated != null && generated.fragment().contains("uniform float Time;");
        uniforms = uniforms(ShaderGraphEdits.parameters(root));
        String id = "editor-preview/" + name;
        ShaderSource source = null;
        if (generated != null) {
            source = PackShaders.source(id, generated);
            status.text("Compiled · GLSL " + generated.version());
            status.color(EditorStyles.TEXT_MUTED);
            code.text(generated.vertex() == null ? generated.fragment()
                    : generated.fragment() + "\n// ---- vertex shader ----\n\n" + generated.vertex());
        } else {
            List<ShaderGraphCompiler.Problem> all = report.all();
            status.text(all.isEmpty() ? "Not compiled" : all.get(0).message());
            status.color(EditorStyles.ERROR_RED);
            code.text("");
            Integer fallback = fallback(root);
            if (fallback != null) source = PackShaders.fallback(id, fallback);
        }
        if (source != null) shader = ShaderHandle.source(id, source.vertexSource(), source.fragmentSource());
        canvas.redraw();
    }

    private void paint(DrawScope draw) {
        var b = canvas.layoutBounds();
        float cell = 10.0f;
        for (float y = 0; y < b.height(); y += cell) {
            for (float x = 0; x < b.width(); x += cell) {
                boolean light = ((int) (x / cell) + (int) (y / cell)) % 2 == 0;
                draw.rect(b.x() + x, b.y() + y, Math.min(cell, b.width() - x), Math.min(cell, b.height() - y),
                        Paint.fill(light ? LIGHT : DARK));
            }
        }
        if (shader == null) return;
        float inset = 12.0f;
        draw.pushClip(b.x(), b.y(), b.width(), b.height());
        try {
            draw.shader(shader, b.x() + inset, b.y() + inset, b.width() - inset * 2.0f, b.height() - inset * 2.0f,
                    uniforms, ShaderDrawOptions.defaults());
        } finally {
            draw.popClip();
        }
    }

    /**
     * @return строка состояния; нужна тестам
     */
    String statusText() {
        return status.text();
    }

    /**
     * @return показанный код шейдера; нужен тестам
     */
    String codeText() {
        return code.text();
    }

    /**
     * @return шейдер, который рисует предпросмотр, или {@code null}
     */
    ShaderHandle shader() {
        return shader;
    }
}
