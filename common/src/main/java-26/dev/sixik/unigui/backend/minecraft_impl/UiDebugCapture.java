package dev.sixik.unigui.backend.minecraft_impl;

import com.mojang.blaze3d.buffers.GpuBuffer;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.CommandEncoder;
import com.mojang.blaze3d.systems.GpuDevice;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.GpuTexture;
import dev.sixik.unigui.api.backend.UniGuiLogger;
import dev.sixik.unigui.api.backend.UniGuiRuntime;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;

import java.io.File;
import java.io.IOException;

/**
 * Отладочный захват кадра UniGUI для Minecraft 26.x (только для разработки).
 *
 * <p>Включается системным свойством {@code -Dunigui.debug.capture=<demo>}, где {@code <demo>} —
 * {@code demo}, {@code complex}, {@code scene} или {@code scene_blocks}. Без свойства класс ничего не делает.</p>
 *
 * <p>Сценарий: на титульном экране открывается демо; через {@link #SETTLE_FRAMES} кадров в
 * {@code <gameDir>/unigui-capture} сохраняются все страницы слоя UniGUI, переносимые на экран в этом кадре
 * ({@code layer_*.png}, с альфой), а в следующем кадре — итоговая картинка окна ({@code screen.png});
 * после записи файлов игра закрывается. Так по файлам видно, теряется изображение при отрисовке в слой или при
 * переносе слоя на экран.</p>
 */
public final class UiDebugCapture {
    private static final UniGuiLogger LOGGER = UniGuiRuntime.logger(UiDebugCapture.class);
    private static final String MODE = System.getProperty("unigui.debug.capture", "");
    /**
     * Включён ли захват.
     */
    static final boolean ENABLED = !MODE.isEmpty();
    private static final int TITLE_FRAMES = 40;
    /**
     * Перезагрузка ресурсов короткая: экран загрузки снимается раньше, пока она идёт.
     */
    private static final int SETTLE_FRAMES = "loading".equals(MODE) ? 6 : 60;
    /**
     * Кадр, на котором выполняется клик из {@code unigui.debug.click}.
     */
    private static final int CLICK_FRAME = 20;
    /**
     * Необязательный клик {@code "x,y"} в единицах GUI, например чтобы открыть всплывающее окно.
     */
    private static final String CLICK = System.getProperty("unigui.debug.click", "");
    /**
     * Необязательное нажатие клавиши (GLFW-код) на том же кадре, что и клик.
     */
    private static final int KEY = Integer.getInteger("unigui.debug.key", -1);
    /**
     * Необязательная прокрутка {@code "x,y,delta"} (единицы GUI, delta в щелчках колеса; минус — вниз) на кадре клика.
     */
    private static final String SCROLL = System.getProperty("unigui.debug.scroll", "");
    /**
     * Необязательные действия над виджетами экрана через {@code ;}: {@code id} нажимает кнопку, {@code id=0.6} двигает
     * ползунок. Выполняются по одному, по {@link #ACTION_FRAMES} кадров на каждое; захват ждёт последнего.
     */
    private static final String[] ACTIONS = System.getProperty("unigui.debug.widgets", "").split(";");
    private static final int ACTION_FRAMES = 8;
    private static int nextAction;
    /**
     * Сколько кадров замерять время extract экрана перед захватом (0 — без замера).
     */
    private static final int BENCH_FRAMES = Integer.getInteger("unigui.debug.bench", 0);
    private static long[] benchSamples;
    private static int benchCount;
    private static long extractStart;

    private static int titleFrames;
    private static int screenFrames;
    private static boolean opened;
    private static boolean captureLayers;
    private static boolean finished;
    private static int layerIndex;
    private static int pending;

    private UiDebugCapture() {
    }

    /**
     * Вызывается каждый кадр из extract текущего экрана (или HUD, если экрана нет).
     *
     * @param screen текущий экран или {@code null}
     */
    public static void onScreenExtract(Screen screen) {
        if (!ENABLED) return;
        long elapsed = extractStart != 0L ? System.nanoTime() - extractStart : 0L;
        extractStart = 0L;
        Minecraft minecraft = Minecraft.getInstance();
        if (finished) {
            if (pending == 0) {
                LOGGER.info("UniGUI capture: done, stopping");
                minecraft.stop();
            }
            return;
        }
        if (!opened) {
            // Ждём конца загрузки ресурсов: до неё компоненты предметов не привязаны.
            // В мире (запуск с --quickPlaySingleplayer) демо открывается так же: там уже есть компоненты предметов
            // и сущности. Без мира — с титульного экрана.
            boolean ready = screen instanceof TitleScreen || minecraft.level != null;
            if (ready && MinecraftClientCompat.overlay() == null && ++titleFrames > TITLE_FRAMES) {
                opened = true;
                LOGGER.info("UniGUI capture: opening '{}'", MODE);
                if ("layers".equals(MODE)) {
                    // HUD и overlay поверх инвентаря (нужен мир).
                    LOGGER.info("UniGUI capture: {}", dev.sixik.unigui.tests.LayerTestCommands.enable("hud"));
                    LOGGER.info("UniGUI capture: {}", dev.sixik.unigui.tests.LayerTestCommands.enable("overlay"));
                    MinecraftClientCompat.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(minecraft.player));
                } else if ("hud".equals(MODE)) {
                    LOGGER.info("UniGUI capture: {}", dev.sixik.unigui.tests.LayerTestCommands.enable("hud"));
                } else if ("loading".equals(MODE)) {
                    LOGGER.info("UniGUI capture: {}", dev.sixik.unigui.tests.LayerTestCommands.enable("loading"));
                } else if ("scene".equals(MODE)) {
                    dev.sixik.unigui.tests.SceneMeshDemo.openDemo();
                } else if ("scene_blocks".equals(MODE)) {
                    dev.sixik.unigui.tests.SceneMeshDemo.openBlocksDemo();
                } else if ("scene_tutorial".equals(MODE)) {
                    dev.sixik.unigui.tests.SceneTutorialDemo.open();
                } else if ("scene_furnace".equals(MODE)) {
                    dev.sixik.unigui.tests.SceneTutorialDemo.openFurnace();
                } else if ("demo_shop".equals(MODE)) {
                    dev.sixik.unigui.demo.mod.DemoShopMod.open();
                } else if ("editor".equals(MODE)) {
                    dev.sixik.unigui.demo.ui.editor.UiEditorScreen.open();
                } else if (MODE.startsWith("editor:")) {
                    // editor:<проект> — как /unigui editor <проект>
                    dev.sixik.unigui.demo.ui.editor.UiEditorScreen.open(MODE.substring("editor:".length()));
                } else if ("complex".equals(MODE)) {
                    dev.sixik.unigui.tests.ComplexUiDemo.openDemo();
                } else {
                    dev.sixik.unigui.tests.UniGuiDemo.openDemo();
                }
            }
            return;
        }
        boolean counted = switch (MODE) {
            case "layers" -> screen != null;
            case "hud" -> screen == null && minecraft.level != null;
            case "loading" -> LoadingScreenRender.isLoading();
            default -> screen instanceof MinecraftWidgetScreen;
        };
        if (!counted) return;
        screenFrames++;
        if (BENCH_FRAMES > 0 && screenFrames > SETTLE_FRAMES / 2) {
            if (benchSamples == null) benchSamples = new long[BENCH_FRAMES];
            if (benchCount < BENCH_FRAMES) {
                benchSamples[benchCount++] = elapsed;
                // Держим захват, пока не набраны кадры замера.
                if (benchCount < BENCH_FRAMES) screenFrames = Math.min(screenFrames, SETTLE_FRAMES - 1);
                else logBench();
            }
        }
        if (nextAction < ACTIONS.length && !ACTIONS[0].isEmpty() && screenFrames == CLICK_FRAME) {
            act(screen, ACTIONS[nextAction++]);
            screenFrames -= ACTION_FRAMES;
            return;
        }
        if (screenFrames == CLICK_FRAME && !SCROLL.isEmpty()) scroll(screen);
        if (screenFrames == CLICK_FRAME && !CLICK.isEmpty()) click(screen);
        if (screenFrames == CLICK_FRAME + 2 && !CLICK.isEmpty()) {
            LOGGER.info("UniGUI capture: text input active = {}", MinecraftInputCompat.textInputActive());
        }
        if (screenFrames == CLICK_FRAME && KEY >= 0 && screen != null) {
            LOGGER.info("UniGUI capture: key {} -> {}", KEY,
                    screen.keyPressed(MinecraftInputCompat.keyEvent(KEY, 0, 0)));
        }
        if (screenFrames == SETTLE_FRAMES) {
            // Слои этого кадра уже нарисованы; страницы снимаются в следующем кадре при переносе.
            captureLayers = true;
        } else if (screenFrames == SETTLE_FRAMES + 1) {
            captureLayers = false;
            // Основная цель сейчас содержит результат предыдущего кадра (того, чьи слои сняты).
            dump(MinecraftGpuCompat.mainRenderTarget().getColorTexture(), "screen", true);
            finished = true;
        }
    }

    private static void act(Screen screen, String action) {
        if (!(screen instanceof MinecraftWidgetScreen widgets)) return;
        if (action.startsWith("@")) { // @x,y — щелчок в точке окна, в пикселях
            String[] point = action.substring(1).split(",");
            double scale = Minecraft.getInstance().getWindow().getGuiScale();
            double x = Double.parseDouble(point[0].trim()) / scale;
            double y = Double.parseDouble(point[1].trim()) / scale;
            LOGGER.info("UniGUI capture: click {} -> {}", action, widgets.mouseClicked(x, y, 0));
            widgets.mouseReleased(x, y, 0);
            return;
        }
        if (!action.isEmpty() && "+-~^".indexOf(action.charAt(0)) >= 0) {
            input(widgets, action);
            return;
        }
        int value = action.lastIndexOf('=');
        dev.sixik.unigui.api.widget.Widget target = find(widgets.root(), value < 0 ? action : action.substring(0, value));
        LOGGER.info("UniGUI capture: {} -> {}", action, target == null ? "not found" : target.getClass().getSimpleName());
        if (target instanceof dev.sixik.unigui.widgets.interaction.Button button) button.click();
        if (target instanceof dev.sixik.unigui.widgets.interaction.Slider slider && value > 0) {
            slider.value(Float.parseFloat(action.substring(value + 1)));
        }
    }

    /**
     * Ввод через обработчики Minecraft, как от настоящих мыши и клавиатуры: {@code +id,x,y} нажимает левую кнопку,
     * {@code ~id,x,y} ведёт мышь, {@code -id,x,y} отпускает; {@code ^код,модификаторы} нажимает клавишу (коды GLFW).
     * Точка отсчитывается от левого верхнего угла виджета, отрицательная — от правого нижнего. С {@code r} в конце
     * ({@code +id,x,y,r}) кнопка правая.
     */
    private static void input(MinecraftWidgetScreen screen, String action) {
        Minecraft minecraft = Minecraft.getInstance();
        long window = minecraft.getWindow().handle();
        String[] parts = action.substring(1).split(",");
        try {
            if (action.charAt(0) == '^') {
                java.lang.reflect.Method press = net.minecraft.client.KeyboardHandler.class.getDeclaredMethod("keyPress",
                        long.class, int.class, net.minecraft.client.input.KeyEvent.class);
                press.setAccessible(true);
                var event = MinecraftInputCompat.keyEvent(Integer.parseInt(parts[0]), 0, Integer.parseInt(parts[1]));
                press.invoke(minecraft.keyboardHandler, window, 1, event);
                press.invoke(minecraft.keyboardHandler, window, 0, event);
            } else {
                var bounds = find(screen.root(), parts[0]).layoutBounds();
                float x = Float.parseFloat(parts[1]);
                float y = Float.parseFloat(parts[2]);
                double scale = screen.uiScale();
                double windowX = (bounds.x() + x + (x < 0.0f ? bounds.width() : 0.0f)) * scale;
                double windowY = (bounds.y() + y + (y < 0.0f ? bounds.height() : 0.0f)) * scale;
                var mouse = minecraft.mouseHandler;
                java.lang.reflect.Method move = mouse.getClass().getDeclaredMethod("onMove",
                        long.class, double.class, double.class, double.class, double.class);
                java.lang.reflect.Method button = mouse.getClass().getDeclaredMethod("onButton",
                        long.class, MouseButtonInfo.class, int.class);
                move.setAccessible(true);
                button.setAccessible(true);
                move.invoke(mouse, window, windowX, windowY, windowX - mouse.xpos(), windowY - mouse.ypos());
                mouse.handleAccumulatedMovement();
                if (action.charAt(0) != '~') {
                    MouseButtonInfo info = new MouseButtonInfo(MinecraftInputCompat.nativeMouseButton(parts.length > 3 ? 1 : 0), 0);
                    button.invoke(mouse, window, info, action.charAt(0) == '+' ? 1 : 0);
                }
            }
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.warn("UniGUI capture: input {} failed", action, failure);
        }
        var focused = screen.uiContext().focusManager().focusedWidget();
        LOGGER.info("UniGUI capture: input {} -> focused {}{}", action, focused,
                focused instanceof dev.sixik.unigui.widgets.interaction.TextArea area
                        ? " scroll " + area.scrollX() + "," + area.scrollY() + " selected '" + area.selectedText() + "'" : "");
    }

    private static dev.sixik.unigui.api.widget.Widget find(dev.sixik.unigui.api.widget.Widget widget, String id) {
        if (id.equals(widget.id())) return widget;
        for (dev.sixik.unigui.api.widget.Widget child : widget.children()) {
            dev.sixik.unigui.api.widget.Widget found = find(child, id);
            if (found != null) return found;
        }
        return null;
    }

    private static void scroll(Screen screen) {
        if (screen == null) return;
        String[] parts = SCROLL.split(",");
        if (parts.length != 3) {
            LOGGER.warn("UniGUI capture: unigui.debug.scroll must be x,y,delta, got '{}'", SCROLL);
            return;
        }
        try {
            double x = Double.parseDouble(parts[0].trim());
            double y = Double.parseDouble(parts[1].trim());
            double delta = Double.parseDouble(parts[2].trim());
            LOGGER.info("UniGUI capture: scroll {},{} by {} -> {}", x, y, delta, screen.mouseScrolled(x, y, 0.0, delta));
        } catch (NumberFormatException invalid) {
            LOGGER.warn("UniGUI capture: invalid unigui.debug.scroll '{}'", SCROLL);
        }
    }

    /**
     * Сохраняет страницу слоя, если сейчас кадр захвата.
     *
     * @param texture текстура страницы
     * @param note    описание переноса (для лога)
     */
    static void onLayerBlit(GpuTexture texture, String note) {
        if (!ENABLED || !captureLayers) return;
        String name = "layer_" + (layerIndex++);
        LOGGER.info("UniGUI capture: {} <- {}", name, note);
        dump(texture, name, false);
    }

    /**
     * Записывает статистику буферов в кадре 3D-захвата.
     *
     * @param meshes  число отправленных на GPU мешей.
     * @param draws   число вызовов GPU после инстансирования.
     * @param uploads число загрузок с момента создания рендерера.
     * @param cached  число пар GPU-буферов в кэше.
     */
    static void onSceneRendered(int meshes, int draws, long uploads, int cached) {
        if (capturing() && ("scene".equals(MODE) || "scene_blocks".equals(MODE))) {
            LOGGER.info("UniGUI scene capture: {} meshes in {} draws, {} mesh uploads, {} cached meshes",
                    meshes, draws, uploads, cached);
        }
    }

    /**
     * @return {@code true}, если сейчас кадр захвата (для подробного лога)
     */
    static boolean capturing() {
        return ENABLED && captureLayers;
    }

    /**
     * Вызывается в начале extract экрана (для замера).
     */
    public static void beginExtract() {
        if (ENABLED) extractStart = System.nanoTime();
    }

    private static void logBench() {
        long[] sorted = java.util.Arrays.copyOf(benchSamples, benchCount);
        java.util.Arrays.sort(sorted);
        long sum = 0L;
        int over8 = 0;
        for (long value : sorted) {
            sum += value;
            if (value > 8_000_000L) over8++;
        }
        LOGGER.info(String.format(java.util.Locale.ROOT,
                "UniGUI bench: %d frames, avg %.2f ms, p50 %.2f, p95 %.2f, p99 %.2f, max %.2f, >8ms %d",
                benchCount, sum / 1e6 / benchCount, sorted[benchCount / 2] / 1e6,
                sorted[(int) (benchCount * 0.95)] / 1e6, sorted[(int) (benchCount * 0.99)] / 1e6,
                sorted[benchCount - 1] / 1e6, over8));
    }

    private static void click(Screen screen) {
        String[] parts = CLICK.split(",");
        double x = Double.parseDouble(parts[0].trim());
        double y = Double.parseDouble(parts[1].trim());
        MouseButtonEvent event = new MouseButtonEvent(x, y, new MouseButtonInfo(MinecraftInputCompat.nativeMouseButton(0), 0));
        LOGGER.info("UniGUI capture: click at {},{}", x, y);
        screen.mouseMoved(x, y);
        if (clickThroughMouseHandler(x, y)) return;
        screen.mouseClicked(event, false);
        screen.mouseReleased(event);
    }

    /**
     * Кликает через {@code MouseHandler.onButton}, как настоящая мышь: так проходят и перехваты ввода
     * screen-overlay слоёв, стоящие на вызовах экрана. Поля и метод берутся рефлексией по именам Mojang, это
     * работает только в dev-запуске.
     *
     * @param x координата X в единицах GUI
     * @param y координата Y в единицах GUI
     * @return {@code true}, если клик отправлен; иначе нужно звать экран напрямую
     */
    private static boolean clickThroughMouseHandler(double x, double y) {
        Minecraft minecraft = Minecraft.getInstance();
        try {
            Object handler = minecraft.mouseHandler;
            Class<?> type = handler.getClass();
            int scale = minecraft.getWindow().getGuiScale();
            java.lang.reflect.Field xpos = type.getDeclaredField("xpos");
            java.lang.reflect.Field ypos = type.getDeclaredField("ypos");
            xpos.setAccessible(true);
            ypos.setAccessible(true);
            xpos.setDouble(handler, x * scale);
            ypos.setDouble(handler, y * scale);
            java.lang.reflect.Method onButton = type.getDeclaredMethod("onButton", long.class, MouseButtonInfo.class, int.class);
            onButton.setAccessible(true);
            MouseButtonInfo info = new MouseButtonInfo(MinecraftInputCompat.nativeMouseButton(0), 0);
            long window = minecraft.getWindow().handle();
            onButton.invoke(handler, window, info, 1);
            onButton.invoke(handler, window, info, 0);
            LOGGER.info("UniGUI capture: click sent through MouseHandler");
            return true;
        } catch (ReflectiveOperationException | RuntimeException failure) {
            LOGGER.warn("UniGUI capture: MouseHandler click failed ({}), calling the screen", failure.toString());
            return false;
        }
    }

    private static void dump(GpuTexture texture, String name, boolean opaque) {
        if (texture == null) {
            LOGGER.warn("UniGUI capture: {} has no texture", name);
            return;
        }
        String directoryName = switch (MODE) {
            case "scene" -> "unigui-capture/scene";
            case "scene_blocks" -> "unigui-capture/scene_blocks";
            case "scene_tutorial" -> "unigui-capture/scene_tutorial";
            case "scene_furnace" -> "unigui-capture/scene_furnace";
            default -> "unigui-capture";
        };
        File directory = new File(Minecraft.getInstance().gameDirectory, directoryName);
        directory.mkdirs();
        int width = texture.getWidth(0);
        int height = texture.getHeight(0);
        GpuDevice device = RenderSystem.getDevice();
        GpuBuffer buffer = device.createBuffer(() -> "UniGUI capture " + name,
                GpuBuffer.USAGE_COPY_DST | GpuBuffer.USAGE_MAP_READ, (long) width * height * 4L);
        CommandEncoder encoder = device.createCommandEncoder();
        pending++;
        encoder.copyTextureToBuffer(texture, buffer, 0L, () -> {
            try (NativeImage image = new NativeImage(width, height, false)) {
                MinecraftGpuCompat.readBuffer(encoder, buffer, data -> {
                    for (int y = 0; y < height; y++) {
                        for (int x = 0; x < width; x++) {
                            int abgr = data.getInt((x + y * width) * 4);
                            image.setPixelABGR(x, height - y - 1, opaque ? abgr | 0xFF000000 : abgr);
                        }
                    }
                });
                File file = new File(directory, name + ".png");
                image.writeToFile(file);
                LOGGER.info("UniGUI capture: wrote {} ({}x{})", file, width, height);
            } catch (IOException | RuntimeException exception) {
                LOGGER.warn("UniGUI capture: failed to write {}: {}", name, exception.toString());
            } finally {
                buffer.close();
                pending--;
            }
        }, 0);
    }
}
