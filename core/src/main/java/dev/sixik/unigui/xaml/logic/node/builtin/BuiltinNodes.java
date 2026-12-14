package dev.sixik.unigui.xaml.logic.node.builtin;

import dev.sixik.unigui.xaml.logic.DocumentNodes;
import dev.sixik.unigui.xaml.logic.node.NodeRegistry;

/**
 * Встроенные ноды графа компонента. Порядок регистрации — порядок палитры: события, поток, вычисления, параметры и
 * переменные, функции, анимации, виджеты, структуры, компоненты; служебные ноды в палитре не показываются.
 */
public final class BuiltinNodes {
    private BuiltinNodes() {
    }

    /**
     * Регистрирует встроенные ноды; вызывает {@link NodeRegistry} при загрузке.
     */
    public static void register() {
        NodeRegistry.register(
                DocumentNodes.OnEvent.class, DocumentNodes.CustomEvent.class, DocumentNodes.FunctionReturn.class,
                FlowNodes.Branch.class, FlowNodes.Sequence.class, FlowNodes.ForEach.class, FlowNodes.ForEachSet.class,
                FlowNodes.ForEachMap.class, FlowNodes.Repeat.class, FlowNodes.While.class, DocumentNodes.Delay.class,
                FlowNodes.Print.class,
                MathNodes.Add.class, MathNodes.Subtract.class, MathNodes.Multiply.class, MathNodes.Divide.class,
                MathNodes.Compare.class, MathNodes.Min.class, MathNodes.Max.class, MathNodes.Modulo.class,
                MathNodes.Round.class,
                MathNodes.And.class, MathNodes.Or.class, MathNodes.Not.class, MathNodes.Select.class,
                MathNodes.Concat.class, MathNodes.Contains.class, MathNodes.ToNumber.class,
                CollectionNodes.MakeList.class, CollectionNodes.Get.class, CollectionNodes.Length.class,
                CollectionNodes.Contains.class, CollectionNodes.IndexOf.class, CollectionNodes.Add.class,
                CollectionNodes.Remove.class, CollectionNodes.RemoveAt.class, CollectionNodes.Replace.class,
                CollectionNodes.ToSet.class,
                CollectionNodes.MakeSet.class, CollectionNodes.SetAdd.class, CollectionNodes.SetRemove.class,
                CollectionNodes.SetContains.class, CollectionNodes.SetLength.class, CollectionNodes.SetToList.class,
                CollectionNodes.Union.class, CollectionNodes.Intersection.class, CollectionNodes.Difference.class,
                CollectionNodes.MakeMap.class, CollectionNodes.Find.class, CollectionNodes.MapAdd.class,
                CollectionNodes.MapRemove.class, CollectionNodes.MapContains.class, CollectionNodes.MapLength.class,
                CollectionNodes.Keys.class, CollectionNodes.Values.class,
                DocumentNodes.Literal.class,
                DocumentNodes.ParamGet.class, DocumentNodes.ParamSet.class,
                DocumentNodes.VarGet.class, DocumentNodes.VarSet.class, DocumentNodes.VarAddItem.class,
                DocumentNodes.VarRemoveItem.class, DocumentNodes.VarClear.class,
                DocumentNodes.FunctionCall.class, DocumentNodes.NativeCall.class, DocumentNodes.NativeParent.class,
                DocumentNodes.AnimationPlay.class, DocumentNodes.AnimationReverse.class, DocumentNodes.AnimationStop.class,
                DocumentNodes.AnimationIsPlaying.class, DocumentNodes.AnimationFinished.class,
                DocumentNodes.Raise.class, DocumentNodes.CallRegistered.class, DocumentNodes.CallCustomEvent.class,
                DocumentNodes.WidgetReference.class, DocumentNodes.WidgetCreate.class,
                DocumentNodes.WidgetGet.class, DocumentNodes.WidgetSet.class, DocumentNodes.WidgetSetShaderParameter.class,
                DocumentNodes.WidgetAddChild.class, DocumentNodes.WidgetClear.class,
                DocumentNodes.StructMake.class, DocumentNodes.StructBreak.class, DocumentNodes.StructWith.class,
                DocumentNodes.ComponentCreate.class, DocumentNodes.ComponentGet.class, DocumentNodes.ComponentSet.class,
                DocumentNodes.ComponentSend.class, DocumentNodes.DispatcherBind.class,
                DocumentNodes.DispatcherUnbind.class, DocumentNodes.CancelDelay.class, DocumentNodes.FlowReroute.class,
                DocumentNodes.ValueReroute.class, DocumentNodes.FunctionEntry.class);
    }
}
