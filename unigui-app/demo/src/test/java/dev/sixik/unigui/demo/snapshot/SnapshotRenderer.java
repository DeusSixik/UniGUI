package dev.sixik.unigui.demo.snapshot;

import dev.sixik.unigui.api.core.FrameContext;
import dev.sixik.unigui.api.core.FramePhase;
import dev.sixik.unigui.api.layout.LayoutContext;
import dev.sixik.unigui.api.math.ColorView;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.math.Transform;
import dev.sixik.unigui.api.render.DrawCommand;
import dev.sixik.unigui.api.render.DrawList;
import dev.sixik.unigui.api.render.DrawMesh;
import dev.sixik.unigui.api.render.DrawVertex;
import dev.sixik.unigui.api.render.Paint;
import dev.sixik.unigui.api.render.RenderBackend;
import dev.sixik.unigui.api.render.RenderTarget;
import dev.sixik.unigui.api.render.TransformLayer;
import dev.sixik.unigui.api.render.VectorPath;
import dev.sixik.unigui.api.text.FontFace;
import dev.sixik.unigui.api.text.Fonts;
import dev.sixik.unigui.api.text.RichText;
import dev.sixik.unigui.api.text.TextRun;
import dev.sixik.unigui.api.widget.Widget;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.impl.render.DefaultRenderContext;
import dev.sixik.unigui.impl.text.AwtFontFace;
import dev.sixik.unigui.impl.widget.WidgetBase;
import dev.sixik.unigui.widgets.containers.ChildContainer;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.Shape;
import java.awt.geom.AffineTransform;
import java.awt.geom.Area;
import java.awt.geom.Ellipse2D;
import java.awt.geom.Line2D;
import java.awt.geom.Path2D;
import java.awt.geom.Rectangle2D;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.Deque;

/**
 * Рисует дерево виджетов в PNG без Minecraft и OpenGL: тот же цикл кадра, что у экрана (tick, measure, arrange, render),
 * но команды списка отрисовки исполняет Java2D. Нужен, чтобы вид редактора можно было посмотреть и сравнить из тестов.
 * Текстуры и шейдеры здесь не поддерживаются: вместо них рисуется серая заглушка.
 */
public final class SnapshotRenderer implements RenderBackend {
    private final float width;
    private final float height;
    private final float scale;
    private final Widget root;
    private final DefaultUIContext context = new DefaultUIContext();
    private final Font baseFont = new Font("Arial", Font.PLAIN, 10);
    private final FontFace face = new AwtFontFace("snapshot", baseFont);
    private long frame;
    private Graphics2D graphics;
    private AffineTransform base;
    private final Deque<Shape> clips = new ArrayDeque<>();

    /**
     * @param root   корень интерфейса
     * @param width  логическая ширина окна
     * @param height логическая высота окна
     * @param scale  масштаб логического пикселя в пиксели картинки
     */
    public SnapshotRenderer(Widget root, float width, float height, float scale) {
        this.root = root;
        this.width = width;
        this.height = height;
        this.scale = scale;
        if (root instanceof WidgetBase widget) widget.setUiContextInternal(context);
        Fonts.global().defaultFace(face);
    }

    /** Прогоняет несколько кадров без вывода: так очереди мутаций и отложенные раскладки успевают примениться. */
    public void settle(int frames) {
        for (int i = 0; i < frames; i++) frame(null);
    }

    /** @return контекст, к которому привязан корень */
    public DefaultUIContext context() {
        return context;
    }

    /**
     * Рисует кадр в файл.
     *
     * @param file куда записать PNG
     * @throws IOException если файл не записался
     */
    public void write(Path file) throws IOException {
        BufferedImage image = new BufferedImage(Math.round(width * scale), Math.round(height * scale),
                BufferedImage.TYPE_INT_ARGB);
        Graphics2D target = image.createGraphics();
        target.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        target.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
        target.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_ON);
        target.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
        target.setColor(Color.BLACK);
        target.fillRect(0, 0, image.getWidth(), image.getHeight());
        frame(target);
        target.dispose();
        Files.createDirectories(file.toAbsolutePath().getParent());
        ImageIO.write(image, "png", file.toFile());
    }

    private void frame(Graphics2D target) {
        applyAll(root);
        context.dispatcher().drain();
        root.tick(new FrameContext(frame, 1.0f / 60.0f, 0.0f, FramePhase.ANIMATION));
        root.measure(new LayoutContext(width, height));
        root.arrange(new MutableRect(0.0f, 0.0f, width, height));
        applyAll(root);
        DrawList list = new DrawList();
        root.render(new DefaultRenderContext(list).backend(this));
        frame++;
        if (target != null) {
            graphics = target;
            base = AffineTransform.getScaleInstance(scale, scale);
            clips.clear();
            render(list, null);
        }
    }

    private static void applyAll(Widget widget) {
        if (widget instanceof ChildContainer panel) panel.applyQueuedMutations();
        for (Widget child : widget.children()) applyAll(child);
    }

    // ------------------------------------------------------------------ RenderBackend

    @Override
    public float measureTextWidth(String text) {
        float total = 0.0f;
        if (text == null) return total;
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            total += face.advance(codePoint, TextRun.DEFAULT_PIXEL_SIZE);
            i += Character.charCount(codePoint);
        }
        return total;
    }

    @Override
    public boolean usesGlyphAdvances() {
        return true;
    }

    @Override
    public float measureTextWidth(RichText text) {
        return dev.sixik.unigui.impl.text.TextEngine.measureLineWidth(text, face);
    }

    @Override
    public FontFace defaultTextFace() {
        return face;
    }

    @Override
    public void beginFrame(FrameContext frame) {
    }

    @Override
    public void endFrame() {
    }

    @Override
    public void render(DrawList drawList, RenderTarget target) {
        for (DrawCommand command : drawList.commands()) {
            draw(command);
        }
    }

    private void draw(DrawCommand command) {
        switch (command.type()) {
            case RECT -> shape(command, new Rectangle2D.Float(bx(command), by(command), bw(command), bh(command)));
            case ROUNDED_RECT -> {
                float radius = Math.abs(command.radius()) * 2.0f;
                shape(command, new RoundRectangle2D.Float(bx(command), by(command), bw(command), bh(command), radius, radius));
            }
            case CIRCLE -> shape(command, new Ellipse2D.Float(bx(command), by(command), bw(command), bh(command)));
            case LINE -> shape(command, new Line2D.Float(command.bounds().x(), command.bounds().y(),
                    command.bounds().x() + command.bounds().width(), command.bounds().y() + command.bounds().height()));
            case PATH -> shape(command, AffineTransform.getTranslateInstance(command.bounds().x(), command.bounds().y())
                    .createTransformedShape(path(command.path())));
            case TEXT -> text(command);
            case MESH -> mesh(command);
            case TEXTURE, SHADER -> {
                graphics.setTransform(matrix(command));
                if (clips.peek() == null) graphics.setClip(null);
                else {
                    AffineTransform current = graphics.getTransform();
                    graphics.setTransform(new AffineTransform());
                    graphics.setClip(deviceClip());
                    graphics.setTransform(current);
                }
                if (command.texture() != null && command.texture().nativeHandle() instanceof java.awt.image.BufferedImage image) {
                    RectView uv = command.uv();
                    graphics.drawImage(image, Math.round(bx(command)), Math.round(by(command)),
                            Math.round(bx(command) + bw(command)), Math.round(by(command) + bh(command)),
                            Math.round(uv.x() * image.getWidth()), Math.round(uv.y() * image.getHeight()),
                            Math.round((uv.x() + uv.width()) * image.getWidth()),
                            Math.round((uv.y() + uv.height()) * image.getHeight()), null);
                    return;
                }
                graphics.setColor(new Color(90, 90, 90, 120));
                graphics.fill(new Rectangle2D.Float(bx(command), by(command), bw(command), bh(command)));
            }
            case PUSH_CLIP -> pushClip(command);
            case POP_CLIP -> {
                if (!clips.isEmpty()) clips.pop();
            }
            default -> {
            }
        }
    }

    private static float bx(DrawCommand command) {
        return Math.min(command.bounds().x(), command.bounds().x() + command.bounds().width());
    }

    private static float by(DrawCommand command) {
        return Math.min(command.bounds().y(), command.bounds().y() + command.bounds().height());
    }

    private static float bw(DrawCommand command) {
        return Math.abs(command.bounds().width());
    }

    private static float bh(DrawCommand command) {
        return Math.abs(command.bounds().height());
    }

    private void shape(DrawCommand command, Shape shape) {
        Paint paint = command.paint();
        prepare(command, paint.color());
        if (paint.isStroke() || command.type().name().equals("LINE")) {
            float[] dash = paint.dashed() ? new float[]{paint.dashLength(), paint.dashGap()} : null;
            graphics.setStroke(new BasicStroke(Math.max(0.1f, paint.strokeWidth()), BasicStroke.CAP_BUTT,
                    BasicStroke.JOIN_ROUND, 4.0f, dash, paint.dashOffset()));
            graphics.draw(shape);
        } else {
            graphics.fill(shape);
        }
    }

    private void prepare(DrawCommand command, ColorView color) {
        graphics.setTransform(matrix(command));
        graphics.setClip(null);
        if (!clips.isEmpty()) {
            AffineTransform current = graphics.getTransform();
            graphics.setTransform(new AffineTransform());
            graphics.setClip(deviceClip());
            graphics.setTransform(current);
        }
        graphics.setColor(awt(color));
    }

    private Shape deviceClip() {
        return clips.peek();
    }

    private void pushClip(DrawCommand command) {
        Shape rect = matrix(command).createTransformedShape(new Rectangle2D.Float(bx(command), by(command),
                bw(command), bh(command))).getBounds2D();
        Shape parent = clips.peek();
        if (parent == null) {
            clips.push(rect);
        } else {
            Area area = new Area(parent);
            area.intersect(new Area(rect));
            clips.push(area);
        }
    }

    private AffineTransform matrix(DrawCommand command) {
        AffineTransform matrix = new AffineTransform(base);
        Object[] layers = command.transformStackElements();
        for (int i = 0, size = command.transformStackSize(); i < size; i++) {
            TransformLayer layer = (TransformLayer) layers[i];
            if (layer != null) apply(matrix, layer.bounds(), layer.transform());
        }
        apply(matrix, command.bounds(), command.transform());
        return matrix;
    }

    private static void apply(AffineTransform matrix, RectView bounds, Transform transform) {
        if (bounds == null || transform == null) return;
        float pivotX = bounds.x() + transform.pivot().x();
        float pivotY = bounds.y() + transform.pivot().y();
        matrix.translate(transform.position().x(), transform.position().y());
        matrix.translate(pivotX, pivotY);
        if (transform.rotationDegrees() != 0.0f) matrix.rotate(Math.toRadians(transform.rotationDegrees()));
        matrix.scale(transform.scale().x(), transform.scale().y());
        matrix.translate(-pivotX, -pivotY);
    }

    private static Path2D path(VectorPath source) {
        Path2D.Float path = new Path2D.Float();
        boolean open = false;
        if (source == null) return path;
        for (VectorPath.Element element : source.elements()) {
            switch (element.verb()) {
                case MOVE_TO -> {
                    path.moveTo(element.x1(), element.y1());
                    open = true;
                }
                case LINE_TO -> {
                    if (!open) {
                        path.moveTo(element.x1(), element.y1());
                        open = true;
                    } else {
                        path.lineTo(element.x1(), element.y1());
                    }
                }
                case QUADRATIC_TO -> path.quadTo(element.x1(), element.y1(), element.x2(), element.y2());
                case CUBIC_TO -> path.curveTo(element.x1(), element.y1(), element.x2(), element.y2(), element.x3(), element.y3());
                case CLOSE -> path.closePath();
                default -> {
                }
            }
        }
        return path;
    }

    private java.awt.Paint meshPaint;

    private void mesh(DrawCommand command) {
        DrawMesh mesh = command.mesh();
        if (mesh == null) return;
        if (linearGradient(command, mesh)) return;
        Object[] vertices = mesh.vertexElements();
        for (int i = 0; i + 2 < mesh.vertexCount(); i += 3) {
            DrawVertex a = (DrawVertex) vertices[i];
            DrawVertex b = (DrawVertex) vertices[i + 1];
            DrawVertex c = (DrawVertex) vertices[i + 2];
            prepare(command, a.color());
            Path2D.Float triangle = new Path2D.Float();
            triangle.moveTo(a.x(), a.y());
            triangle.lineTo(b.x(), b.y());
            triangle.lineTo(c.x(), c.y());
            triangle.closePath();
            java.awt.Paint plain = graphics.getPaint();
            meshPaint = null;
            gradient(command, a, b, c);
            gradient(command, b, c, a);
            gradient(command, c, a, b);
            graphics.setPaint(meshPaint != null ? meshPaint : plain);
            graphics.fill(triangle);
        }
    }

    /** У непрерывного градиента сглаживается только внешний контур, без швов между треугольниками. */
    private boolean linearGradient(DrawCommand command, DrawMesh mesh) {
        if (mesh.vertexCount() < 6 || mesh.vertexCount() % 6 != 0) return false;
        var vertices = mesh.vertices();
        var first = vertices.get(0);
        var last = vertices.get(mesh.vertexCount() - 1);
        boolean vertical = first.x() == last.x();
        float length = vertical ? last.y() - first.y() : last.x() - first.x();
        if (!(length > 0) || !vertical && first.y() != last.y()) return false;
        ColorView a = first.color(), b = last.color();
        if (awt(a).equals(awt(b))) return false;
        Path2D.Float contour = new Path2D.Float();
        for (int i = 0; i < mesh.vertexCount(); i++) {
            var v = vertices.get(i);
            float t = (vertical ? v.y() - first.y() : v.x() - first.x()) / length;
            ColorView c = v.color();
            if (t < 0 || t > 1 || Math.abs(c.r() - (a.r() + t * (b.r() - a.r()))) > 0.0001f
                    || Math.abs(c.g() - (a.g() + t * (b.g() - a.g()))) > 0.0001f
                    || Math.abs(c.b() - (a.b() + t * (b.b() - a.b()))) > 0.0001f
                    || Math.abs(c.a() - (a.a() + t * (b.a() - a.a()))) > 0.0001f) return false;
            if (i % 3 == 0) contour.moveTo(v.x(), v.y());
            else contour.lineTo(v.x(), v.y());
            if (i % 3 == 2) contour.closePath();
        }
        prepare(command, a);
        graphics.setPaint(new java.awt.GradientPaint(first.x(), first.y(), awt(a), last.x(), last.y(), awt(b)));
        graphics.fill(contour);
        return true;
    }

    /** Линейный переход, если у ребра {@code ab} один цвет, а у вершины {@code c} другой. */
    private void gradient(DrawCommand command, DrawVertex a, DrawVertex b, DrawVertex c) {
        prepare(command, c.color());
        java.awt.Color far = graphics.getColor();
        prepare(command, b.color());
        java.awt.Color same = graphics.getColor();
        prepare(command, a.color());
        java.awt.Color near = graphics.getColor();
        float dx = b.x() - a.x();
        float dy = b.y() - a.y();
        float length = dx * dx + dy * dy;
        if (!near.equals(same) || near.equals(far) || length <= 0.0f) return;
        float t = ((c.x() - a.x()) * dx + (c.y() - a.y()) * dy) / length;
        java.awt.geom.Point2D foot = new java.awt.geom.Point2D.Float(a.x() + dx * t, a.y() + dy * t);
        java.awt.geom.Point2D tip = new java.awt.geom.Point2D.Float(c.x(), c.y());
        if (foot.distance(tip) > 0.01) meshPaint = new java.awt.GradientPaint(foot, near, tip, far);
    }

    private void text(DrawCommand command) {
        RichText rich = command.richText();
        float x = command.bounds().x();
        float y = command.bounds().y();
        if (rich == null) {
            if (command.text() == null) return;
            drawRun(command, command.text(), face, TextRun.DEFAULT_PIXEL_SIZE, 0, command.paint().color(), x,
                    y + face.metrics(TextRun.DEFAULT_PIXEL_SIZE).ascent());
            return;
        }
        // Как в игровом рендерере, фрагменты строки разделяют базовую линию, но имеют свои метрики.
        float ascent = 0;
        for (TextRun run : rich.textRuns()) {
            FontFace current = run.font() == null ? face : run.font();
            ascent = Math.max(ascent, current.metrics(run.pixelSize()).ascent());
        }
        boolean hasGlyph = false;
        for (TextRun run : rich.textRuns()) {
            if (run.text().isEmpty()) continue;
            FontFace current = run.font() == null ? face : run.font();
            ColorView color = run.color() != null ? run.color() : command.paint().color();
            if (hasGlyph) x += run.trackingAdvance();
            x += drawRun(command, run.text(), current, run.pixelSize(), run.trackingAdvance(), color, x, y + ascent);
            hasGlyph = true;
        }
    }

    private float drawRun(DrawCommand command, String text, FontFace current, float size, float spacing,
                          ColorView color, float x, float baseline) {
        if (text == null || text.isEmpty()) return 0.0f;
        prepare(command, color);
        Font font = current instanceof AwtFontFace awt ? awt.source() : baseFont;
        Font sized = font.deriveFont(size);
        float cursor = x;
        // Логический шрифт сам подставляет глифы, которых нет в физическом: иконочные символы рисуются как в игре.
        Font fallback = new Font(Font.DIALOG, Font.PLAIN, 10).deriveFont(size);
        for (int i = 0; i < text.length(); ) {
            int codePoint = text.codePointAt(i);
            int count = Character.charCount(codePoint);
            String glyph = text.substring(i, i + count);
            if (i > 0) cursor += spacing;
            Font using = sized.canDisplay(codePoint) ? sized : fallback;
            graphics.setFont(using);
            graphics.drawString(glyph, cursor, baseline);
            cursor += current.advance(codePoint, size);
            i += count;
        }
        return cursor - x;
    }

    private static Color awt(ColorView color) {
        return new Color(clamp(color.r()), clamp(color.g()), clamp(color.b()), clamp(color.a()));
    }

    private static float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}
