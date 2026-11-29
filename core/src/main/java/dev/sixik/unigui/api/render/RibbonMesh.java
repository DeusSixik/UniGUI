package dev.sixik.unigui.api.render;

import dev.sixik.unigui.api.docs.*;
import dev.sixik.unigui.api.math.ColorView;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;

import java.util.List;

/**
 * Generator of textured ribbon meshes along polylines: roads, cables, routes, graph edges.
 *
 * <p>The ribbon is constructed from a centerline polyline and a width: each path point produces a pair of
 * vertices (left/right of the center), and adjacent pairs are connected by two triangles.
 * Inner joints use miter joins (averaged normal of adjacent segments) with a length clamp so sharp corners
 * do not produce infinite spikes. Ends use butt caps (flat cuts).
 * Optional circular joint dots ({@code jointDots}) cover gaps with discs at sharp turns and 180° reversals
 * where the miter degenerates.</p>
 *
 * <p>UVs: {@code u} runs across the ribbon ({@code 0..1}), {@code v} runs along the path in units of
 * {@code distance / textureLength}. With {@link TextureWrap#REPEAT}, the texture tiles along the ribbon
 * without stretching: set {@code textureLength} to the length of one tile in the same units as the path points.
 * For vertical stripe textures (gradient along {@code v}, such as 1x8 cables), enable {@code swapUv} so
 * {@code u} runs along the path and {@code v} runs across, rotating the texture by 90 degrees.</p>
 *
 * <p>Degenerate segments (zero length, NaN) are skipped. Paths with fewer than two valid points produce
 * an empty mesh.</p>
 *
 * <pre>{@code
 * DrawMesh road = RibbonMesh.builder(points)
 *         .width(12.0f)
 *         .textureLength(32.0f)
 *         .build(tint);
 * draw.addMesh(road, roadTexture);
 * }</pre>
 */
@AiDoc(
        summary = "Procedural textured ribbon mesh generator along polylines for rendering roads, cables, traces, pipelines, and graph edges.",
        purpose = "Expands a sequence of 2D centerline points into a triangulated strip with miter joins, butt caps, circular joint dots, UV mapping, and viewport clipping.",
        useWhen = {
                "Draw continuous textured connections like power cables, pipes, or wiring between nodes.",
                "Render procedural roads, circuit loops, or curved graph traces with seamless texture tiling.",
                "Generate custom triangulated meshes with miter corner clamping and joint smoothing."
        },
        criticalRules = {
                "Degenerate segments (zero length or NaN) are safely skipped. Paths with fewer than 2 valid points return an empty mesh.",
                "Set textureLength equal to the desired world-space length of one texture tile to prevent stretching when using REPEAT wrapping.",
                "Use swapUv(true) for vertical stripe textures (where gradient/pattern runs vertically) to rotate the texture 90 degrees along the path.",
                "For sharp turns or loops where miter joins clamp severely, enable jointDots(true) to cover seam gaps with circular disks."
        },
        related = {"RibbonOptions", "DrawMesh", "DrawPoint", "DrawVertex", "DrawScope", "TextureHandle"},
        examples = {
                @AiDoc.Example(
                        title = "Building a Textured Power Cable",
                        order = 10,
                        code = """
                                List<DrawPoint> path = List.of(
                                        new DrawPoint(20.0f, 40.0f),
                                        new DrawPoint(80.0f, 90.0f),
                                        new DrawPoint(160.0f, 60.0f)
                                );
                                DrawMesh cable = RibbonMesh.builder(path)
                                        .width(8.0f)
                                        .textureLength(32.0f)
                                        .swapUv(true)
                                        .build(ColorView.WHITE);
                                scope.addMesh(cable, cableTexture);
                                """),
                @AiDoc.Example(
                        title = "Closed Circuit Loop with Joint Disks",
                        order = 20,
                        code = """
                                List<DrawPoint> corners = List.of(
                                        new DrawPoint(50.0f, 50.0f),
                                        new DrawPoint(250.0f, 50.0f),
                                        new DrawPoint(200.0f, 180.0f),
                                        new DrawPoint(80.0f, 150.0f)
                                );
                                DrawMesh track = RibbonMesh.builder(corners)
                                        .width(16.0f)
                                        .textureLength(48.0f)
                                        .closed(true)
                                        .jointDots(true)
                                        .jointSegments(16)
                                        .build(ColorView.rgb(200, 200, 200));
                                scope.addMesh(track, roadTexture);
                                """)
        })
@WikiPage(
        title = "<key:ribbon.mesh.title>",
        slug = "ribbon-mesh",
        category = "<key:ribbon.mesh.category>",
        summary = "<key:ribbon.mesh.summary>",
        order = 40)
@WikiSection(
        title = "<key:ribbon.mesh.section.overview.title>",
        markdown = "<key:ribbon.mesh.section.overview.body>",
        order = 10)
@WikiSection(
        title = "<key:ribbon.mesh.section.geometry.title>",
        markdown = "<key:ribbon.mesh.section.geometry.body>",
        order = 20)
@WikiSection(
        title = "<key:ribbon.mesh.section.uv.title>",
        markdown = "<key:ribbon.mesh.section.uv.body>",
        order = 30)
@WikiSection(
        title = "<key:ribbon.mesh.section.joints.title>",
        markdown = "<key:ribbon.mesh.section.joints.body>",
        order = 40)
@WikiSection(
        title = "<key:ribbon.mesh.section.culling.title>",
        markdown = "<key:ribbon.mesh.section.culling.body>",
        order = 50)
@WikiSection(
        title = "<key:ribbon.mesh.section.builder.title>",
        markdown = "<key:ribbon.mesh.section.builder.body>",
        order = 60)
@WikiExample(
        title = "<key:ribbon.mesh.example.cable.title>",
        code = "<key:ribbon.mesh.example.cable.code>",
        order = 10)
@WikiExample(
        title = "<key:ribbon.mesh.example.track.title>",
        code = "<key:ribbon.mesh.example.track.code>",
        order = 20)
public final class RibbonMesh {
    /**
     * Maximum miter length at joints measured in half-widths of the ribbon.
     */
    public static final float DEFAULT_MITER_LIMIT = 4.0f;

    private RibbonMesh() {
    }

    /**
     * Creates a ribbon builder for a path.
     *
     * @param points centerline polyline in destination coordinates; {@code null} points are ignored
     * @return new builder
     */
    @WikiMethod(
            title = "<key:ribbon.mesh.method.builder.title>",
            summary = "<key:ribbon.mesh.method.builder.summary>",
            order = 10)
    @WikiReturn("<key:ribbon.mesh.method.builder.return>")
    public static Builder builder(
            @WikiParameter(name = "points", description = "<key:ribbon.mesh.method.builder.points>")
            List<DrawPoint> points) {
        return new Builder(points);
    }

    /**
     * Builds a ribbon in a single call with default settings.
     *
     * @param points        centerline polyline
     * @param width         ribbon width
     * @param textureLength length of one texture tile along the path
     * @param tint          vertex color
     * @return ribbon mesh; empty if the path is degenerate
     */
    @WikiMethod(
            title = "<key:ribbon.mesh.method.ribbon.title>",
            summary = "<key:ribbon.mesh.method.ribbon.summary>",
            order = 20)
    @WikiReturn("<key:ribbon.mesh.method.ribbon.return>")
    public static DrawMesh ribbon(
            @WikiParameter(name = "points", description = "<key:ribbon.mesh.method.ribbon.points>")
            List<DrawPoint> points,
            @WikiParameter(name = "width", description = "<key:ribbon.mesh.method.ribbon.width>")
            float width,
            @WikiParameter(name = "textureLength", description = "<key:ribbon.mesh.method.ribbon.texture_length>")
            float textureLength,
            @WikiParameter(name = "tint", description = "<key:ribbon.mesh.method.ribbon.tint>")
            ColorView tint) {
        return builder(points).width(width).textureLength(textureLength).build(tint);
    }

    /**
     * Fluent ribbon builder.
     */
    @AiDoc(
            summary = "Fluent builder for configuring and assembling polyline ribbon meshes.",
            purpose = "Provides parameter chaining for width, texture tile length, miter clamping, loop closure, UV swapping, joint disks, and viewport culling.",
            useWhen = {
                    "Configure detailed procedural mesh parameters before tessellation.",
                    "Apply RibbonOptions configurations or individual builder setters."
            },
            criticalRules = {
                    "Non-positive or NaN widths produce an empty DrawMesh.",
                    "Negative or NaN texture lengths are normalized to 1.0.",
                    "Culling skips off-screen segments while continuously advancing path distance t to preserve texture alignment."
            },
            related = {"RibbonMesh", "RibbonOptions", "DrawMesh", "DrawPoint"}
    )
    public static final class Builder {
        private final List<DrawPoint> points;
        /**
         * Reusable scratch buffer for two segment miter normals (4 floats).
         */
        private final float[] normalScratch = new float[4];
        private float width = 8.0f;
        private float textureLength = 32.0f;
        private float miterLimit = DEFAULT_MITER_LIMIT;
        private boolean closed;
        private boolean swapUv;
        private boolean flipU;
        private boolean flipV;
        private boolean jointDots;
        private int jointSegments;
        private boolean clipEnabled;
        private float clipX;
        private float clipY;
        private float clipWidth;
        private float clipHeight;

        private Builder(List<DrawPoint> points) {
            this.points = points;
        }

        /**
         * Computes the joint miter normal without allocations, writing the result into a scratch array.
         *
         * <p>The previous version allocated {@code new float[2]} on every call
         * (up to 6 arrays per segment: 2 joints × (2 normals + result)).
         * Here normals are computed as scalars and the result is written into {@code out} at
         * {@code offset}. The math is identical: averaged normal of adjacent segments,
         * clamped to {@code min(1/cos, limit)}.</p>
         *
         * @param clean  cleaned path coordinates (x/y pairs)
         * @param count  number of path points
         * @param index  joint index
         * @param closed {@code true} for a closed contour
         * @param limit  miter limit in half-widths
         * @param out    scratch buffer of at least {@code offset + 2} elements
         * @param offset output offset in {@code out}
         */
        private static void jointNormalInto(float[] clean, int count, int index,
                                            boolean closed, float limit, float[] out, int offset) {
            int prev = index - 1;
            int next = index + 1;
            if (closed) {
                prev = (index + count - 1) % count;
                next = (index + 1) % count;
            } else {
                if (prev < 0) {
                    segmentNormalInto(clean, index, index + 1, out, offset);
                    return;
                }
                if (next >= count) {
                    segmentNormalInto(clean, index - 1, index, out, offset);
                    return;
                }
            }
            float inDx = clean[index * 2] - clean[prev * 2];
            float inDy = clean[index * 2 + 1] - clean[prev * 2 + 1];
            float inLength = (float) Math.sqrt(inDx * inDx + inDy * inDy);
            float inNx;
            float inNy;
            if (inLength > 0.0f) {
                inNx = -inDy / inLength;
                inNy = inDx / inLength;
            } else {
                inNx = 0.0f;
                inNy = 1.0f;
            }
            float outDx = clean[next * 2] - clean[index * 2];
            float outDy = clean[next * 2 + 1] - clean[index * 2 + 1];
            float outLength = (float) Math.sqrt(outDx * outDx + outDy * outDy);
            float outNx;
            float outNy;
            if (outLength > 0.0f) {
                outNx = -outDy / outLength;
                outNy = outDx / outLength;
            } else {
                outNx = 0.0f;
                outNy = 1.0f;
            }
            float mx = inNx + outNx;
            float my = inNy + outNy;
            float lengthSquared = mx * mx + my * my;
            if (!(lengthSquared > 1e-8f)) {
                // 180° reversal: miter is undefined, use the incoming segment normal.
                out[offset] = inNx;
                out[offset + 1] = inNy;
                return;
            }
            float length = (float) Math.sqrt(lengthSquared);
            mx /= length;
            my /= length;
            // Miter length is inversely proportional to the cosine of the half-angle:
            // dot(miter, incomingNormal) = cos(halfAngle).
            float cosine = mx * inNx + my * inNy;
            float scale = cosine > 1e-4f ? Math.min(1.0f / cosine, limit) : limit;
            out[offset] = mx * scale;
            out[offset + 1] = my * scale;
        }

        private static void segmentNormalInto(float[] clean, int from, int to, float[] out, int offset) {
            float dx = clean[to * 2] - clean[from * 2];
            float dy = clean[to * 2 + 1] - clean[from * 2 + 1];
            float length = (float) Math.sqrt(dx * dx + dy * dy);
            if (!(length > 0.0f)) {
                out[offset] = 0.0f;
                out[offset + 1] = 1.0f;
                return;
            }
            out[offset] = -dy / length;
            out[offset + 1] = dx / length;
        }

        private static float[] cleanPoints(List<DrawPoint> points, boolean closed) {
            float[] buffer = new float[Math.max(4, points.size() * 2)];
            int size = 0;
            float lastX = Float.NaN;
            float lastY = Float.NaN;
            for (DrawPoint point : points) {
                if (point == null) continue;
                float x = point.x();
                float y = point.y();
                if (!Float.isFinite(x) || !Float.isFinite(y)) continue;
                if (size >= 2) {
                    float dx = x - lastX;
                    float dy = y - lastY;
                    if (dx * dx + dy * dy < 1e-8f) continue;
                }
                buffer[size++] = x;
                buffer[size++] = y;
                lastX = x;
                lastY = y;
            }
            if (closed && size >= 4) {
                float dx = buffer[size - 2] - buffer[0];
                float dy = buffer[size - 1] - buffer[1];
                if (dx * dx + dy * dy < 1e-8f) size -= 2;
            }
            float[] result = new float[size];
            System.arraycopy(buffer, 0, result, 0, size);
            return result;
        }

        private static float sanitizeWidth(float value) {
            if (!Float.isFinite(value) || value <= 0.0f) return 0.0f;
            return value * 0.5f;
        }

        private static float sanitizeTileLength(float value) {
            return Float.isFinite(value) && value > 0.0f ? value : 1.0f;
        }

        private static float sanitize(float value, float fallback) {
            return Float.isFinite(value) ? value : fallback;
        }

        /**
         * Mirrors a UV coordinate: {@code f(c) = -c}.
         *
         * <p>Formula:
         * <pre>
         *   f(c) = -c
         * </pre>
         *
         * <p>Variables:
         * <ul>
         *   <li><b>c</b> — source UV coordinate in tile units ({@code distance / textureLength}
         *   along the path, {@code 0..1} across).</li>
         *   <li><b>f(c)</b> — mirrored coordinate.</li>
         * </ul>
         *
         * <p>Method parameter mapping:
         * <ul>
         *   <li>{@code c} &larr; {@code coordinate}</li>
         * </ul>
         *
         * <p>Global mirroring is continuous everywhere, unlike per-tile
         * {@code tile + (1 - fract)}: that caused discontinuities at integer tile boundaries
         * ({@code 0.999 -> 0.001}, yet {@code 1.0 -> 2.0}), causing the GPU to interpolate across
         * an entire tile between adjacent vertices and produce a visible seam.
         * Here {@code fract(-c) = 1 - fract(c)} (mod 1), so mirroring within each tile under
         * {@code REPEAT} wrap is preserved with zero jumps:
         * {@code flip(a) - flip(b) = -(a - b)}.
         *
         * <p>Only meaningful with {@code REPEAT}/{@code MIRRORED_REPEAT}: under
         * {@code CLAMP}, negative coordinates clamp to the texture edge.
         *
         * @param coordinate source UV coordinate in tile units
         * @param flip       {@code true} to mirror; {@code false} returns the coordinate unchanged
         * @return mirrored coordinate {@code -coordinate} or original value
         */
        private static float flip(float coordinate, boolean flip) {
            if (!flip) return coordinate;
            return -coordinate;
        }

        /**
         * Sets the ribbon width.
         *
         * @param width width; non-positive or NaN produces an empty mesh
         * @return this builder
         */
        public Builder width(float width) {
            this.width = width;
            return this;
        }

        /**
         * Sets the length of one texture tile along the path.
         *
         * <p>{@code v = distance / textureLength}. With {@code REPEAT} wrap, the texture
         * repeats every {@code textureLength} path units.</p>
         *
         * @param textureLength tile length; non-positive or NaN is normalized to {@code 1}
         * @return this builder
         */
        public Builder textureLength(float textureLength) {
            this.textureLength = textureLength;
            return this;
        }

        /**
         * Sets the miter limit at joints in half-widths of the ribbon.
         *
         * <p>At sharp corners, the averaged normal elongates; clamping prevents spikes from
         * shooting off to infinity (visually causing a slight corner pinch).</p>
         *
         * @param miterLimit limit; values less than {@code 1} are normalized to {@code 1}
         * @return this builder
         */
        public Builder miterLimit(float miterLimit) {
            this.miterLimit = miterLimit;
            return this;
        }

        /**
         * Closes the path: the last segment connects the end back to the start.
         *
         * @param closed {@code true} for a closed contour
         * @return this builder
         */
        public Builder closed(boolean closed) {
            this.closed = closed;
            return this;
        }

        /**
         * Rotates the texture by 90 degrees: {@code u} runs along the path
         * ({@code distance / textureLength}), {@code v} runs across the ribbon ({@code 0..1}).
         *
         * <p>Useful for vertical stripe textures where the gradient/pattern runs along {@code v}:
         * 1x8 cables, wires, hoses. Without this flag, such a stripe stretches its gradient
         * along the entire ribbon.</p>
         *
         * @param swapUv {@code true} to swap U and V
         * @return this builder
         */
        public Builder swapUv(boolean swapUv) {
            this.swapUv = swapUv;
            return this;
        }

        /**
         * Mirrors the texture along U: {@code u} is replaced by {@code 1 - u} within the tile.
         *
         * <p>Applied after {@link #swapUv(boolean)}: flips the final U coordinate.
         * Useful when the texture gradient/pattern faces the wrong direction across
         * or along the ribbon.</p>
         *
         * @param flipU {@code true} to mirror U
         * @return this builder
         */
        public Builder flipU(boolean flipU) {
            this.flipU = flipU;
            return this;
        }

        /**
         * Mirrors the texture along V: {@code v} is replaced by {@code 1 - v} within the tile.
         *
         * <p>Applied after {@link #swapUv(boolean)}: flips the final V coordinate.</p>
         *
         * @param flipV {@code true} to mirror V
         * @return this builder
         */
        public Builder flipV(boolean flipV) {
            this.flipV = flipV;
            return this;
        }

        /**
         * Applies immutable ribbon options in a single call.
         *
         * <p>Replaces chaining {@code closed/miterLimit/swapUv/flipU/flipV}: one
         * options object instead of five setters. {@code null} is ignored.</p>
         *
         * @param options ribbon options or {@code null}
         * @return this builder
         */
        public Builder options(RibbonOptions options) {
            if (options == null) return this;
            this.closed = options.closed();
            this.miterLimit = options.miterLimit();
            this.swapUv = options.swapUv();
            this.flipU = options.flipU();
            this.flipV = options.flipV();
            this.jointDots = options.jointDots();
            this.jointSegments = options.jointSegments();
            return this;
        }

        /**
         * Enables circular joint dots at inner corners.
         *
         * <p>On sharp turns a mitered ribbon can leave gaps or overlaps; a disc with radius
         * equal to half the ribbon width covers the corner regardless of sharpness.</p>
         *
         * @param jointDots {@code true} to draw discs at joints
         * @return this builder
         */
        public Builder jointDots(boolean jointDots) {
            this.jointDots = jointDots;
            return this;
        }

        /**
         * Sets the segment count for circular joint dots.
         *
         * @param jointSegments disc segment count; {@code 0} auto-selects by radius
         * @return this builder
         */
        public Builder jointSegments(int jointSegments) {
            this.jointSegments = Math.max(0, jointSegments);
            return this;
        }

        /**
         * Enables culling of off-screen segments against a clip rectangle.
         *
         * <p>A segment is skipped if its bounding box (expanded by half the ribbon width on each side)
         * does not intersect the clip rect. Path distance continues advancing so texture alignment
         * never breaks at visibility boundaries. Joint dots are emitted only at visible vertices.</p>
         *
         * @param x      visible rect X in path coordinates
         * @param y      visible rect Y in path coordinates
         * @param width  visible rect width; non-positive disables culling
         * @param height visible rect height; non-positive disables culling
         * @return this builder
         */
        public Builder clip(float x, float y, float width, float height) {
            if (!(width > 0.0f) || !(height > 0.0f)
                    || !Float.isFinite(x) || !Float.isFinite(y)) {
                this.clipEnabled = false;
                return this;
            }
            this.clipEnabled = true;
            this.clipX = x;
            this.clipY = y;
            this.clipWidth = width;
            this.clipHeight = height;
            return this;
        }

        /**
         * Builds the ribbon mesh.
         *
         * @param tint color of all vertices; {@code null} defaults to white
         * @return mesh of {@code 6 * segments} vertices plus joint discs, or an empty mesh
         */
        public DrawMesh build(ColorView tint) {
            float halfWidth = sanitizeWidth(width);
            if (points == null || halfWidth <= 0.0f) return new DrawMesh(List.of());
            float tileLength = sanitizeTileLength(textureLength);
            float limit = Math.max(1.0f, sanitize(miterLimit, DEFAULT_MITER_LIMIT));

            float[] clean = cleanPoints(points, closed);
            int count = clean.length / 2;
            int segments = closed ? count : count - 1;
            if (count < 2 || segments < 1) return new DrawMesh(List.of());

            ColorView vertexColor = tint == null
                    ? new dev.sixik.unigui.api.math.MutableColor(1.0f, 1.0f, 1.0f, 1.0f)
                    : tint;
            ObjectArrayList<DrawVertex> vertices = new ObjectArrayList<>(segments * 6);
            float distance = 0.0f;
            float[] distances = jointDots ? new float[count] : null;
            boolean[] jointVisible = distances != null && clipEnabled ? new boolean[count] : null;
            // Culling: a miter spike at a joint can protrude beyond the segment bbox by
            // limit half-widths — expand the test by miterRange so spikes are not clipped
            // at the screen edge. The spikes themselves are clamped by limit in jointNormalInto.
            float miterRange = halfWidth * limit;
            for (int i = 0; i < segments; i++) {
                int a = i % count;
                int b = (i + 1) % count;
                float ax = clean[a * 2];
                float ay = clean[a * 2 + 1];
                float bx = clean[b * 2];
                float by = clean[b * 2 + 1];
                float dx = bx - ax;
                float dy = by - ay;
                float length = (float) Math.sqrt(dx * dx + dy * dy);
                if (!(length > 0.0f)) continue;

                float t0 = distance / tileLength;
                float t1 = (distance + length) / tileLength;
                distance += length;
                // Check visibility after advancing distance: t must advance continuously
                // across invisible segments so the texture does not tear at run boundaries.
                if (clipEnabled && !segmentVisible(ax, ay, bx, by, miterRange)) continue;

                jointNormalInto(clean, count, a, closed, limit, normalScratch, 0);
                jointNormalInto(clean, count, b, closed, limit, normalScratch, 2);
                float normalAX = normalScratch[0];
                float normalAY = normalScratch[1];
                float normalBX = normalScratch[2];
                float normalBY = normalScratch[3];
                if (distances != null) {
                    distances[a] = t0;
                    distances[b] = t1;
                }
                if (jointVisible != null) {
                    jointVisible[a] = true;
                    jointVisible[b] = true;
                }
                // Default: u across (0/1), v along (t0/t1). Swapped when swapUv is enabled.
                // flipU/flipV mirror final coordinates within each tile.
                float aLeftU = flip(applySwapU(0.0f, t0), flipU);
                float aLeftV = flip(applySwapV(0.0f, t0), flipV);
                float bLeftU = flip(applySwapU(0.0f, t1), flipU);
                float bLeftV = flip(applySwapV(0.0f, t1), flipV);
                float aRightU = flip(applySwapU(1.0f, t0), flipU);
                float aRightV = flip(applySwapV(1.0f, t0), flipV);
                float bRightU = flip(applySwapU(1.0f, t1), flipU);
                float bRightV = flip(applySwapV(1.0f, t1), flipV);

                float aLeftX = ax + normalAX * halfWidth;
                float aLeftY = ay + normalAY * halfWidth;
                float aRightX = ax - normalAX * halfWidth;
                float aRightY = ay - normalAY * halfWidth;
                float bLeftX = bx + normalBX * halfWidth;
                float bLeftY = by + normalBY * halfWidth;
                float bRightX = bx - normalBX * halfWidth;
                float bRightY = by - normalBY * halfWidth;

                // Two triangles per segment: (aL, bL, bR) and (aL, bR, aR).
                vertices.add(new DrawVertex(aLeftX, aLeftY, aLeftU, aLeftV, vertexColor));
                vertices.add(new DrawVertex(bLeftX, bLeftY, bLeftU, bLeftV, vertexColor));
                vertices.add(new DrawVertex(bRightX, bRightY, bRightU, bRightV, vertexColor));
                vertices.add(new DrawVertex(aLeftX, aLeftY, aLeftU, aLeftV, vertexColor));
                vertices.add(new DrawVertex(bRightX, bRightY, bRightU, bRightV, vertexColor));
                vertices.add(new DrawVertex(aRightX, aRightY, aRightU, aRightV, vertexColor));
            }
            if (distances != null) {
                emitJointDots(vertices, clean, count, distances, jointVisible, halfWidth, vertexColor);
            }
            return DrawMesh.owned(vertices);
        }

        /**
         * Emits circular joint dots at inner path corners.
         *
         * <p>Each joint is a triangle fan of {@code segments} triangles centered at the path point
         * with a radius equal to half the ribbon width. The fan covers gaps left by miter joins
         * at sharp angles and smooths 180° reversals where the miter falls back to the incoming normal.</p>
         *
         * <p>The disc UV is sampled from the ribbon centerline at that path point: {@code 0.5} across
         * and distance {@code t} along. With swap/flip applied, the disc samples the same texel as
         * the ribbon center underneath it so the joint does not stand out as a stripe.</p>
         *
         * <p>Discs are emitted only at bends: if the incoming and outgoing segments are nearly collinear
         * (cosine of angle above {@code 0.999}, i.e., angle below ~2.6°), the miter already produces a
         * seamless ribbon and a disc would be pure overdraw.</p>
         *
         * @param vertices     output mesh vertex list
         * @param clean        cleaned path coordinates (x/y pairs)
         * @param count        number of path points
         * @param distances    distance {@code t} along the path for each point in tile units
         * @param jointVisible visibility flags for path points, or {@code null} if culling is disabled
         * @param halfWidth    half ribbon width in path units
         * @param vertexColor  vertex color
         */
        private void emitJointDots(ObjectArrayList<DrawVertex> vertices, float[] clean, int count,
                                   float[] distances, boolean[] jointVisible,
                                   float halfWidth, ColorView vertexColor) {
            int segments = jointSegments > 0 ? Math.max(3, jointSegments)
                    : Math.max(8, Math.min(32, Math.round(halfWidth * 1.5f)));
            int first = closed ? 0 : 1;
            int last = closed ? count : count - 1;
            for (int index = first; index < last; index++) {
                if (jointVisible != null && !jointVisible[index]) continue;
                if (!isJointBent(clean, count, index)) continue;
                float cx = clean[index * 2];
                float cy = clean[index * 2 + 1];
                float centerU = flip(applySwapU(0.5f, distances[index]), flipU);
                float centerV = flip(applySwapV(0.5f, distances[index]), flipV);
                float prevX = cx + halfWidth;
                float prevY = cy;
                for (int s = 1; s <= segments; s++) {
                    float angle = (float) (s / (float) segments * Math.PI * 2.0);
                    float rimX = cx + (float) Math.cos(angle) * halfWidth;
                    float rimY = cy + (float) Math.sin(angle) * halfWidth;
                    vertices.add(new DrawVertex(cx, cy, centerU, centerV, vertexColor));
                    vertices.add(new DrawVertex(prevX, prevY, centerU, centerV, vertexColor));
                    vertices.add(new DrawVertex(rimX, rimY, centerU, centerV, vertexColor));
                    prevX = rimX;
                    prevY = rimY;
                }
            }
        }

        /**
         * Checks whether the path bends sharply enough at a point to require a joint disc.
         *
         * <p>Formula: cosine of the angle between normalized incoming and outgoing segment directions:
         * <pre>
         *   cos(a) = (in*out) / (|in| * |out|)
         * </pre>
         * A disc is needed when {@code cos(a) < 0.999} (angle greater than ~2.6°).
         * On a straight line the miter already produces an even ribbon and a disc would be pure overdraw.
         * Degenerate directions (zero length after cleaning — shouldn't happen, guarded defensively)
         * are treated as bent: better an extra disc than a gap.</p>
         *
         * @param clean cleaned path coordinates (x/y pairs)
         * @param count number of path points
         * @param index index of the inner point to check
         * @return {@code true} if the angle is sharp enough for a disc
         */
        private boolean isJointBent(float[] clean, int count, int index) {
            int prev = closed ? (index + count - 1) % count : index - 1;
            int next = closed ? (index + 1) % count : index + 1;
            float inX = clean[index * 2] - clean[prev * 2];
            float inY = clean[index * 2 + 1] - clean[prev * 2 + 1];
            float outX = clean[next * 2] - clean[index * 2];
            float outY = clean[next * 2 + 1] - clean[index * 2 + 1];
            float inLength = (float) Math.sqrt(inX * inX + inY * inY);
            float outLength = (float) Math.sqrt(outX * outX + outY * outY);
            if (!(inLength > 0.0f) || !(outLength > 0.0f)) return true;
            float cosine = (inX * outX + inY * outY) / (inLength * outLength);
            return cosine < 0.999f;
        }

        /**
         * Checks whether a segment intersects the clip rect with margin.
         *
         * <p>Tests intersection of the segment's bounding box (expanded by {@code margin} on every side)
         * with the clip rect. The margin covers half the ribbon width plus any miter spike at joints.</p>
         *
         * @param ax     segment start X
         * @param ay     segment start Y
         * @param bx     segment end X
         * @param by     segment end Y
         * @param margin margin around the segment bbox
         * @return {@code true} if the segment may be visible
         */
        private boolean segmentVisible(float ax, float ay, float bx, float by, float margin) {
            float minX = Math.min(ax, bx) - margin;
            float maxX = Math.max(ax, bx) + margin;
            float minY = Math.min(ay, by) - margin;
            float maxY = Math.max(ay, by) + margin;
            return maxX >= clipX && minX <= clipX + clipWidth
                    && maxY >= clipY && minY <= clipY + clipHeight;
        }

        private float applySwapU(float across, float along) {
            return swapUv ? along : across;
        }

        private float applySwapV(float across, float along) {
            return swapUv ? across : along;
        }
    }
}
