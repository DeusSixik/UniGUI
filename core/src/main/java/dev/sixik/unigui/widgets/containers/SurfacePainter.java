package dev.sixik.unigui.widgets.containers;

import dev.sixik.unigui.api.math.MutableColor;
import dev.sixik.unigui.api.math.MutableRect;
import dev.sixik.unigui.api.math.RectView;
import dev.sixik.unigui.api.render.DrawMesh;
import dev.sixik.unigui.api.render.DrawScope;
import dev.sixik.unigui.api.render.DrawVertex;
import dev.sixik.unigui.api.style.SurfaceEffects.*;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

/** Состояние отрисовки создаётся только у поверхностей с эффектами. */
final class SurfacePainter {
    private final MutableColor tint = new MutableColor();
    private final MutableRect meshBounds = new MutableRect();
    private Gradient gradient;
    private Shadow shadow;
    private Glow glow;
    private float phase;
    private float meshRadius;
    private float meshOpacity;
    private int segments;
    private DrawMesh mesh;
    private boolean pulsing;

    void configure(Gradient gradient, Shadow shadow, Glow glow) {
        if (!gradient.equals(this.gradient)) mesh = null;
        if (!glow.equals(this.glow)) {
            phase = 0;
            pulsing = false;
        }
        this.gradient = gradient;
        this.shadow = shadow;
        this.glow = glow;
    }

    boolean hasGradient() {
        return gradient.enabled();
    }

    boolean advance(float seconds) {
        if (!pulsing || !(seconds > 0) || !Float.isFinite(seconds)) return false;
        phase = (float) ((phase + (double) seconds / glow.period()) % 1.0);
        return true;
    }

    void stopPulse() {
        pulsing = false;
    }

    boolean intersects(RectView box, RectView clip) {
        return intersects(box, clip, shadow, glow);
    }

    static boolean intersects(RectView box, RectView clip, Shadow shadow, Glow glow) {
        float g = (glow.rgba() & 255) == 0 ? 0 : glow.radius();
        float r = shadow.radius();
        boolean cast = (shadow.rgba() & 255) != 0;
        return box.x() - Math.max(g, cast ? r - shadow.x() : 0) < clip.x() + clip.width()
                && box.x() + box.width() + Math.max(g, cast ? r + shadow.x() : 0) > clip.x()
                && box.y() - Math.max(g, cast ? r - shadow.y() : 0) < clip.y() + clip.height()
                && box.y() + box.height() + Math.max(g, cast ? r + shadow.y() : 0) > clip.y();
    }

    void behind(DrawScope draw, RectView box, float corner) {
        if ((shadow.rgba() & 255) != 0) {
            halo(draw, box, corner, shadow.x(), shadow.y(), shadow.radius(), shadow.rgba(), 1);
        }
        if (glow.radius() > 0 && (glow.rgba() & 255) != 0) {
            pulsing = glow.period() > 0;
            float strength = pulsing ? 0.65f + 0.35f * (float) Math.cos(phase * Math.PI * 2) : 1;
            halo(draw, box, corner, 0, 0, glow.radius(), glow.rgba(), strength);
        }
    }

    /**
     * Мягкий край из вложенных скруглённых прямоугольников. Альфа каждого слоя
     * учитывает уже нанесённую краску. Число слоёв ограничено даже при большом масштабе.
     */
    private void halo(DrawScope draw, RectView box, float corner, float dx, float dy, float radius, int rgba, float strength) {
        tint.setRgba(rgba);
        float maximum = tint.a() * strength;
        int steps = Math.max(1, Math.min(24, (int) Math.ceil(radius * draw.context().pixelScale())));
        float previous = 0;
        for (int i = 1; i <= steps; i++) {
            float t = (float) i / steps;
            float alpha = maximum * t * t;
            float pad = radius * (1 - (i - 0.5f) / steps);
            tint.set(tint.r(), tint.g(), tint.b(), (alpha - previous) / (1 - previous));
            draw.roundedRectFilled(box.x() + dx - pad, box.y() + dy - pad,
                    box.width() + pad * 2, box.height() + pad * 2, corner + pad, tint);
            previous = alpha;
        }
    }

    /** Градиент строится по поперечным сечениям скруглённой поверхности. */
    void fill(DrawScope draw, RectView bounds, float corner) {
        float radius = Math.min(Math.max(0, corner), Math.min(bounds.width(), bounds.height()) / 2);
        if (gradient.startRgba() == gradient.endRgba()) {
            tint.setRgba(gradient.startRgba());
            draw.roundedRectFilled(bounds.x(), bounds.y(), bounds.width(), bounds.height(), radius, tint);
            return;
        }
        float opacity = draw.context().opacityMultiplier();
        int steps = Math.min(24, (int) Math.ceil(Math.sqrt(radius * draw.context().pixelScale() * 2)));
        if (mesh == null || meshBounds.x() != bounds.x() || meshBounds.y() != bounds.y()
                || meshBounds.width() != bounds.width() || meshBounds.height() != bounds.height()
                || meshRadius != radius || segments != steps || meshOpacity != opacity) {
            meshBounds.set(bounds);
            meshRadius = radius;
            meshOpacity = opacity;
            segments = steps;
            mesh = gradientMesh();
        }
        draw.addMesh(mesh, null);
    }

    private DrawMesh gradientMesh() {
        var vertices = new ObjectArrayList<DrawVertex>((2 * segments + 1) * 6);
        var start = MutableColor.fromRgba(gradient.startRgba());
        var end = MutableColor.fromRgba(gradient.endRgba());
        boolean vertical = gradient.vertical();
        float length = vertical ? meshBounds.height() : meshBounds.width();
        float cross = vertical ? meshBounds.width() : meshBounds.height();
        DrawVertex lastA = null, lastB = null;
        for (int i = 0; i <= 2 * segments + 1; i++) {
            boolean right = i > segments;
            int step = right ? 2 * segments + 1 - i : i;
            double angle = segments == 0 ? 0 : step * Math.PI / (2 * segments);
            float distance = meshRadius * (1 - (float) Math.cos(angle));
            float inset = meshRadius * (1 - (float) Math.sin(angle));
            float axis = right ? length - distance : distance;
            float fraction = axis / length;
            tint.set(start.r() + fraction * (end.r() - start.r()), start.g() + fraction * (end.g() - start.g()),
                    start.b() + fraction * (end.b() - start.b()), (start.a() + fraction * (end.a() - start.a())) * meshOpacity);
            var a = vertex(axis, vertical ? cross - inset : inset);
            var b = vertex(axis, vertical ? inset : cross - inset);
            if (lastA != null) {
                vertices.add(lastA);
                vertices.add(lastB);
                vertices.add(b);
                vertices.add(lastA);
                vertices.add(b);
                vertices.add(a);
            }
            lastA = a;
            lastB = b;
        }
        return DrawMesh.owned(vertices);
    }

    private DrawVertex vertex(float axis, float cross) {
        return gradient.vertical()
                ? new DrawVertex(meshBounds.x() + cross, meshBounds.y() + axis, tint)
                : new DrawVertex(meshBounds.x() + axis, meshBounds.y() + cross, tint);
    }
}
