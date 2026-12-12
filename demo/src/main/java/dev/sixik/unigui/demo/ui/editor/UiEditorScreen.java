package dev.sixik.unigui.demo.ui.editor;

import dev.sixik.unigui.api.core.UnityLikeUIScaleProvider;
import dev.sixik.unigui.api.render.UiRenderPolicy;
import dev.sixik.unigui.api.screen.UniScreen;
import dev.sixik.unigui.api.text.Fonts;
import dev.sixik.unigui.editor.DocumentEditor;
import dev.sixik.unigui.editor.UiEditorTheme;
import dev.sixik.unigui.editor.XamlEditorDocument;
import dev.sixik.unigui.editor.style.EditorIcons;
import dev.sixik.unigui.editor.style.ToolButton;
import dev.sixik.unigui.editor.ui.UiEditor;
import dev.sixik.unigui.impl.core.DefaultUIContext;
import dev.sixik.unigui.xaml.edit.DocumentSource;
import dev.sixik.unigui.xaml.edit.EditorSession;
import dev.sixik.unigui.xaml.load.LoadOptions;
import dev.sixik.unigui.xaml.pack.PackLibrary;
import dev.sixik.unigui.xaml.pack.PackManifest;
import dev.sixik.unigui.xaml.project.Project;

import dev.sixik.unigui.api.backend.UniGuiRuntime;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;

/**
 * Демонстрация редактора интерфейса: проект с экраном, виджетом и структурой, а также те же документы по одному.
 * Проект сохраняется в {@code config/unigui/projects}; одиночные документы живут только в памяти.
 */
public final class UiEditorScreen {
    /** Документ, который открывается в редакторе. */
    public static final String SAMPLE = """
            <VBox id="root" spacing="6" padding="10">
              <Label id="title" text="Profile settings"/>
              <HBox id="nameRow" spacing="6">
                <Label text="Name"/>
                <TextField id="name" text="Steve" width="160" height="22"/>
              </HBox>
              <Checkbox id="sound" text="Sound enabled" checked="true"/>
              <Slider id="volume" min="0" max="100" value="60"/>
              <ProgressBar id="loading" value="0.4"/>
              <HBox id="buttons" spacing="6">
                <Button id="save" text="Save"/>
                <Button id="cancel" text="Cancel"/>
              </HBox>
            </VBox>
            """;

    /** Виджет с поведением: карточка товара с контрактом и графом. */
    public static final String COMPONENT_SAMPLE = """
            <Component x:Name="ProductCard" xmlns:x="https://unigui.dev/xaml">
              <Component.Contract>
                <Param Name="Title" Type="string" Default="Iron Sword"/>
                <Param Name="Price" Type="int" Default="25"/>
                <Event Name="Buy" Direction="Out" Args="title:string"/>
                <Event Name="Refresh" Direction="In"/>
              </Component.Contract>
              <VBox id="card" spacing="4" padding="8">
                <Label id="title" text="{Param Title}"/>
                <Label id="price" text="{Param Price}"/>
                <Button id="buy" text="Buy" onClick="{Raise Buy}"/>
              </VBox>
              <Component.Graph>
                <Node Id="refresh" Type="Event.Refresh" X="0" Y="0"/>
                <Node Id="price" Type="Param.Get" Name="Price" X="0" Y="110"/>
                <Node Id="free" Type="Value.Literal" ValueType="int" Value="0" X="0" Y="190"/>
                <Node Id="paid" Type="Math.Compare" Op="&gt;" X="190" Y="120"/>
                <Node Id="check" Type="Flow.Branch" X="380" Y="0"/>
                <Node Id="reset" Type="Param.Set" Name="Title" value="Refreshed" X="570" Y="-30"/>
                <Node Id="sold" Type="Param.Set" Name="Title" value="Free" X="570" Y="110"/>
                <Wire From="refresh.then" To="check.exec"/>
                <Wire From="price.value" To="paid.a"/>
                <Wire From="free.value" To="paid.b"/>
                <Wire From="paid.result" To="check.condition"/>
                <Wire From="check.true" To="reset.exec"/>
                <Wire From="check.false" To="sold.exec"/>
              </Component.Graph>
            </Component>
            """;

    private UiEditorScreen() {
    }

    /** Открывает редактор проекта демо. */
    public static void open() {
        createProjectScreen().openGui();
    }

    /** @return редактор одного файла с экраном */
    public static UniScreen createScreen() {
        return screen("UI Editor Demo", close -> single("profile.xaml", SAMPLE, close).root());
    }

    /** @return редактор одного файла с виджетом, у которого есть контракт и граф */
    public static UniScreen createComponentScreen() {
        return screen("Widget Editor Demo", close -> single("product_card.xaml", COMPONENT_SAMPLE, close).root());
    }

    /** @return редактор проекта: файлы, вкладки документов, проверка, сохранение и экспорт пака */
    public static UniScreen createProjectScreen() {
        return createProjectScreen(Path.of("config", "unigui"));
    }

    /**
     * @param config папка настроек библиотеки: проекты в {@code projects/}, готовые паки в {@code packs/}
     * @return редактор проекта, сохранённого в этой папке, или примера, если его там ещё нет
     */
    public static UniScreen createProjectScreen(Path config) {
        PackLibrary library = PackLibrary.open(config);
        return screen("UI Editor Demo", close -> {
            // Редактор проекта лежит в рамке: при переходе к другому проекту библиотеки он пересобирается на её месте.
            dev.sixik.unigui.widgets.containers.Box host = new dev.sixik.unigui.widgets.containers.Box();
            host.layout(style -> style.sizePercent(100.0f, 100.0f));
            host.addChild(project(library, close, host).root());
            host.applyQueuedMutations();
            return host;
        });
    }

    /** Шейдер проекта: его можно перетащить на фон виджета. */
    private static final String SUNSET = """
            #version 150

            in vec2 uv;
            out vec4 FragColor;

            void main() {
                vec3 sky = mix(vec3(0.10, 0.12, 0.30), vec3(0.95, 0.45, 0.30), uv.y);
                float sun = smoothstep(0.16, 0.14, distance(uv, vec2(0.5, 0.62)));
                FragColor = vec4(mix(sky, vec3(1.0, 0.85, 0.45), sun), 1.0);
            }
            """;

    /**
     * Проект демо: экран профиля, карточка с графом, структура, готовый магазин из {@link ShopSample} и окно
     * с анимациями из {@link WindowSample}, пример шейдера; лежит в памяти, пока его не
     * сохранят.
     */
    public static Project sampleProject() {
        Project project = Project.create(new PackManifest("demo", "1.0", "Demo shop", "Sample project of the editor demo"));
        project.createScreen("profile");
        project.createComponent("ProductCard");
        project.createStruct("Product");
        project.session("screens/profile.xaml").replaceText(SAMPLE);
        project.session("components/productCard.xaml").replaceText(COMPONENT_SAMPLE);
        project.createStruct("Item");
        project.createComponent("ItemCard");
        project.createScreen("shop");
        project.createScreen("window");
        project.session("structs/item.xaml").replaceText(ShopSample.ITEM);
        project.session("components/itemCard.xaml").replaceText(ShopSample.CARD);
        project.session("screens/shop.xaml").replaceText(ShopSample.SHOP);
        project.session("screens/window.xaml").replaceText(WindowSample.WINDOW);
        project.addResource("shaders/sunset.fsh", SUNSET.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        project.sync();
        return project;
    }

    private static UniScreen screen(String title, Function<Runnable, dev.sixik.unigui.api.widget.Widget> create) {
        DefaultUIContext context = new DefaultUIContext();
        context.scaleProvider(new UnityLikeUIScaleProvider()
                .referenceResolution(1920.0f, 1080.0f)
                .matchBalanced()
                .scaleRange(0.75f, 6.0f)
                .userScale(1.8f));

        UniScreen[] screen = new UniScreen[1];
        dev.sixik.unigui.api.widget.Widget root = create.apply(() -> {
            if (screen[0] != null) screen[0].closeGui();
        });
        screen[0] = new UniScreen(title, root, context)
                .scaleWithGameGui(false)
                .renderPolicy(UiRenderPolicy.vsync()).defaultFont(Fonts.defaultFace());
        return screen[0];
    }

    private static DocumentEditor single(String name, String text, Runnable closeAction) {
        String id = "demo/" + name;
        XamlEditorDocument document = new XamlEditorDocument(id, name,
                EditorSession.open(DocumentSource.memory(id, name, text)));
        return UiEditor.shell(document, LoadOptions.DEFAULT, UiEditorTheme.dark(),
                builder -> builder.frame(frame -> frame.menuBarTrailing(owner -> closeButton(closeAction))));
    }

    /** @return сохранённый проект */
    private static Project openProject(Path folder, Project sample) throws IOException {
        Project saved = Project.open(folder);
        // Если сохраняли отдельные документы, остальных файлов примера в папке нет, а документы на них ссылаются.
        if (!saved.check().isEmpty()) {
            for (Project.Entry entry : sample.entries()) {
                if (!saved.has(entry.path())) saved.addResource(entry.path(), sample.bytes(entry.path()).orElseThrow());
            }
        }
        return saved;
    }

    private static DocumentEditor project(PackLibrary library, Runnable closeAction,
                                          dev.sixik.unigui.widgets.containers.Box host) {
        Path folder = library.projects().resolve("demo");
        Project project = sampleProject();
        if (Files.isRegularFile(folder.resolve(PackManifest.FILE))) {
            try {
                project = openProject(folder, project);
            } catch (IOException | RuntimeException failure) {
                // Пример показать можно, а сохранять его поверх нечитаемого проекта нельзя.
                UniGuiRuntime.logger(UiEditorScreen.class).error("Cannot open the project in {}", folder, failure);
                folder = null;
            }
        }
        if (folder == null) {
            DocumentEditor editor = UiEditor.project(project, null,
                    library.packs().resolve(project.manifest().id() + ".zip"), LoadOptions.DEFAULT, UiEditorTheme.dark(),
                    builder -> builder.frame(frame -> frame.menuBarTrailing(owner -> closeButton(closeAction))));
            UiEditor.openFirst(editor);
            return editor;
        }
        return open(project, folder, library, closeAction, host);
    }

    /** Редактор проекта библиотеки, из которого можно перейти к другому её проекту. */
    private static DocumentEditor open(Project project, Path folder, PackLibrary library, Runnable closeAction,
                                       dev.sixik.unigui.widgets.containers.Box host) {
        DocumentEditor editor = UiEditor.project(project, folder, library, LoadOptions.DEFAULT, UiEditorTheme.dark(),
                builder -> builder.frame(frame -> frame.menuBarTrailing(owner -> closeButton(closeAction))),
                (next, nextFolder) -> {
                    host.clearChildren();
                    host.addChild(open(next, nextFolder, library, closeAction, host).root());
                    host.applyQueuedMutations();
                });
        UiEditor.openFirst(editor);
        return editor;
    }

    private static ToolButton closeButton(Runnable closeAction) {
        ToolButton close = new ToolButton(EditorIcons.CLOSE, "Close Demo", ToolButton.Variant.GHOST);
        close.onClick(event -> closeAction.run());
        return close;
    }
}
