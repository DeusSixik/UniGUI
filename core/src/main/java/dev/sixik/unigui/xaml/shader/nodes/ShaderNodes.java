package dev.sixik.unigui.xaml.shader.nodes;

import dev.sixik.unigui.xaml.logic.node.NodeRegistry;

/**
 * Встроенные ноды графа шейдера. Порядок регистрации — порядок палитры.
 */
public final class ShaderNodes {
    private ShaderNodes() {
    }

    /**
     * Регистрирует встроенные ноды; вызывает {@link NodeRegistry} при загрузке.
     */
    public static void register() {
        NodeRegistry.register(
                InputNodes.Output.class, InputNodes.Input.class, InputNodes.Parameter.class,
                InputNodes.FloatConstant.class, InputNodes.Vector2Constant.class, InputNodes.Vector3Constant.class,
                InputNodes.Vector4Constant.class, InputNodes.ColorConstant.class,
                MathNodes.Add.class, MathNodes.Subtract.class, MathNodes.Multiply.class, MathNodes.Divide.class,
                MathNodes.Lerp.class, MathNodes.Clamp.class, MathNodes.Saturate.class, MathNodes.Smoothstep.class,
                MathNodes.Step.class, MathNodes.Min.class, MathNodes.Max.class, MathNodes.Power.class,
                MathNodes.Modulo.class, MathNodes.Sin.class, MathNodes.Cos.class, MathNodes.Fract.class,
                MathNodes.Floor.class, MathNodes.Round.class, MathNodes.Truncate.class, MathNodes.Abs.class,
                MathNodes.OneMinus.class, MathNodes.Negate.class,
                MathNodes.Split.class, MathNodes.Combine.class, MathNodes.Length.class, MathNodes.Distance.class,
                MathNodes.Dot.class, MathNodes.Normalize.class,
                VectorNodes.BreakVector2.class, VectorNodes.BreakVector3.class, VectorNodes.BreakVector4.class,
                VectorNodes.MakeVector2.class, VectorNodes.MakeVector3.class, VectorNodes.MakeVector4.class,
                VectorNodes.BreakColor.class, VectorNodes.MakeColor.class, VectorNodes.SetAlpha.class,
                VectorNodes.BreakMatrix3.class, VectorNodes.BreakMatrix4.class,
                VectorNodes.MakeMatrix3.class, VectorNodes.MakeMatrix4.class,
                VectorNodes.TransformVector3.class, VectorNodes.TransformVector4.class,
                VectorNodes.TransposeMatrix3.class, VectorNodes.TransposeMatrix4.class,
                VectorNodes.InverseMatrix3.class, VectorNodes.InverseMatrix4.class,
                ColorNodes.Blend.class, ColorNodes.HsvToRgb.class, ColorNodes.RgbToHsv.class, ColorNodes.Gradient.class,
                PatternNodes.SampleTexture.class,
                PatternNodes.Noise.class, PatternNodes.Voronoi.class, PatternNodes.Checker.class,
                PatternNodes.Circle.class, PatternNodes.RoundedRectangle.class, PatternNodes.Line.class,
                PatternNodes.Fill.class, PatternNodes.Stroke.class,
                PatternNodes.TilingOffset.class, PatternNodes.Rotate.class, PatternNodes.Polar.class);
    }
}
