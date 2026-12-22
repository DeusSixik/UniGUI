# Аудит Widget API

Срез `f135931` от 17 декабря 2026 года. Здесь и в CSV зафиксировано исходное поведение. Номера строк относятся к указанной ревизии. Результаты изменений собраны в [повторном аудите](../widget-api-review/README.md) и [справочнике по миграции](../widget-api-reference.md).

**Начать стоит с семейства `Button` и разрешения стилей.** У `RadioButton` две независимые проблемы. Он наследует настройки отступов, выравнивания и фокуса кнопки, но рисует свою подпись. Его собственные `outerSize`, `innerSize` и `textGap` читаются, однако значения из `defaultStyle()` всегда выигрывают у сеттеров. Удаление полей без единого правила приоритетов оставит вторую проблему.

## Масштаб

| Что проверено | Что найдено |
|---|---|
| 127 именованных классов `core` в иерархии `WidgetBase`, включая саму базу | 1 478 объявлений полей экземпляра. Только у трёх нет ни одного чтения в исходниках `core` |
| 75 типов `Schema.builtIns()` | 6 104 пары «тип × свойство» с учётом `id`. По 59 свойств доступны у всех типов |
| Связь Java и XAML | 33 типа из ветки `PanelWidget` не принимают произвольных детей в XAML, хотя Java-база предоставляет API списка детей |
| Общий путь отрисовки | У 15 из 75 типов нет вызова `customRender()` из `render` по цепочке методов самого виджета. У 28 нет `applyTransformOrigin()` из `arrange`. В число 15 входят четыре декларативных узла сцены |
| 123 публичных ключа `StyleKeys` | 119 описаны в `StyleKeyRegistry.builtIns()`. Три ключа `ColorPicker` теряются при записи XML, `RENDERER` имеет отдельный канал |

### Как читать инвентаризацию

- [widgets.csv](widgets.csv) содержит по одной строке на класс. `extends` задаёт цепочку предков, `ownFields` и `ancestorFields` считают собственные поля и поля предков, в том числе private. `measure`, `arrange`, `render`, `state` и `content` указывают класс и начало объявления эффективного метода, иногда с аннотации. `yes` означает достижимый вызов, в том числе условный. `renderChildren` отмечает именно этот метод, специализированный обход может обходиться без него.
- В той же таблице `skippedMeasure`, `skippedArrange` и `skippedRender` перечисляют поля предков, которые читает соответствующая фаза в классе объявления поля, но не в данном потомке. Это кандидаты на ручную проверку. `styleKeys` показывает ссылки из пяти фаз, включая `handle` и `tick`. `xamlExtra` дополняет общий набор ниже. Пустой `xaml` означает, что тип не зарегистрирован напрямую в проверенной встроенной схеме.
- [fields.csv](fields.csv) содержит 1 557 строк. Кроме 1 478 полей виджетов учтены 44 поля `LayoutStyle`, 10 полей `LayoutConstraints` и 25 полей `Surface`. В каждой фазе указан один пример чтения из класса-владельца. `readers` даёт по месту чтения на имя метода и класс, `externalGetters` — места вызова соответствующего геттера из других классов `core` вне XAML. Для объектов данных смотреть прежде всего эти два столбца.
- [style-keys.csv](style-keys.csv) связывает ключ, строковый ID, тип, регистрацию и ссылки в коде. Ссылки включают запись и создание defaults. Для 13 ключей токенов редактора показан косвенный путь через `codeTokenColor(kind)`.

Общие 59 имён XAML по пересечению фактических схем

```text
align alignContent alignItems alignSelf aspectRatio bottom class columnGap enabled
flexBasis flexDirection flexGrow flexShrink flexWrap gridAutoColumns gridAutoFlow
gridAutoRows gridColumn gridColumnSpan gridRow gridRowSpan gridTemplateColumns
gridTemplateRows height horizontalAlignment id justifyContent layoutTransitionsEnabled
left margin marginAuto maxHeight maxWidth minHeight minWidth opacity order overflow
overflowX overflowY padding position right rotation rowGap scale scaleX scaleY style
styleClass top transformOrigin verticalAlignment visibility visible width x y zIndex
```

## 1. Что попадает в каждый экземпляр

| Класс | Родитель | Своих полей | С предками | Классов в ветке, включая корень | Что добавляет |
|---|---|---:|---:|---:|---|
| `WidgetBase` | `Widget` (интерфейс) | 65 | 65 | 127 | События, binding, анимации, transform, два представления layout, focus, style, кэши measure, renderer и команд |
| `PanelWidget` | `WidgetBase` | 5 | 70 | 85 | Список и представление детей, очередь мутаций, снимок и dirty-флаг |
| `SurfaceWidget<T>` | `PanelWidget` | 16 | 86 | 70 | `Surface`, аниматоры параметров, shader maps, overlays, флаги и версии стилей |
| `Box` | `SurfaceWidget<Box>` | 0 | 86 | 34 | Имя типа, строки `StyleProperties` и `AnimationProperties`, публичный конструктор |
| `LinearBox` | `SurfaceWidget<LinearBox>` | 3 | 89 | 19 | Orientation, spacing и масштаб измерения |
| `Button` | `SurfaceWidget<Button>` | 39 | 125 | 14 | Ввод, текст и его кэши, hover/press, focus ring, шеврон, анимации |
| `Checkbox` / `ToggleSwitch` | `ToggleButton → Button` | 11 у каждого | 139 | по 1 | Индикатор и собственное размещение подписи |
| `RadioButton` | `Button` | 10 | 135 | 1 | Выбор, группа, индикатор и подпись |
| `TextInput` / `TextArea` | `Box` | 24 / 48 | 110 / 134 | 10 / 3 | Своя отрисовка фона, рамки и текста |
| `TextWidget` | `WidgetBase` | 29 | 94 | 5 | Отдельная реализация фона, текстуры, рамки, обрезки и текста |

Подсчитаны объявления, без static, синтетических полей компилятора и содержимого объектов по ссылкам. Например, 25 полей `Surface` не добавлены к 139 у `Checkbox`. Это не оценка памяти. Для оценки памяти нужны замеры.

У [Widget](../../core/src/main/java/dev/sixik/unigui/api/widget/Widget.java#L137) есть default-методы `id`, `styleId`, `styleClass`, `style` и `styleClear`, которые могут молча вернуть `this`. `WidgetBase` их переопределяет. Внешний класс, реализующий интерфейс напрямую, может принять конфигурацию и потерять её.

[AnnotationScanner](../../core/src/main/java/dev/sixik/unigui/xaml/schema/AnnotationScanner.java#L55) проходит от потомка к предкам и интерфейсам, оставляет первое подходящее имя с конвертером. `CommonProperties` добавляет общие свойства. Тот факт, что Java-метод переопределён без аннотации, сам по себе не скрывает атрибут предка. `TypeInfo.acceptsChildren()` отдельно определяет правила вложения. Например, `Button` в Java имеет `addChild`, но `measure` считает только подпись и шеврон, а встроенный XAML не допускает свободного списка детей.

## 2. Что можно удалить и что нужно починить

### Нет чтений даже вне layout и render

| Поле | Свидетельство | Действие |
|---|---|---|
| [WindowWidget.dockPaneSeq](../../core/src/main/java/dev/sixik/unigui/widgets/feedback/WindowWidget.java#L114) | Только объявление | Удалить |
| [DatePicker.CenteredText.part](../../core/src/main/java/dev/sixik/unigui/widgets/interaction/DatePicker.java#L481) | Присваивание в строке 486. `renderLabelCustom` передаёт сам `DatePicker` без `Part` | Удалить аргумент и поле либо передавать роль месяца и дня недели в отдельный renderer подписи. Проверить внешний API публичного `Part` |
| [VirtualTableView.dragHeaderPointerId](../../core/src/main/java/dev/sixik/unigui/widgets/data/VirtualTableView.java#L167) | Запись при старте и сбросе в строках 1624 и 1669 | Сначала тест с двумя указателями. При необходимости проверять владельца drag при move/release, иначе удалить поле и лишнюю передачу ID |

### Эффект параметра проверен на командах рисования

Для каждой пары созданы два свежих виджета через `Schema.builtIns()`, текст `Alpha`. Изменён один параметр через `PropertyInfo.apply`, Java-сеттер или typed style. Без темы и backend, `measure(1000 × 400)`, `arrange(160 × 40)`, затем `render` в `DefaultRenderContext(new DrawList())`. Сравнивались `desiredSize`, тип и порядок команд, границы, радиус, текст, цвет и толщина штриха. Для кольца передан `FocusGainedEvent` и проверен фокус, для радио включён выбор с нулевой длительностью перехода.

**М** означает изменившийся размер, **Р** — изменившиеся команды при тех же границах, **0** — обе проверки совпали, **·** — не проверялось. Это проверка конкретной конфигурации без сравнения пикселей на GPU.

| Параметр | Button | ToggleButton | Checkbox | ToggleSwitch | RadioButton | Label / TextBlock |
|---|---|---|---|---|---|---|
| `layout.padding(20)` | 0 | 0 | 0 | 0 | 0 | МР |
| `textPaddingX(23)` | МР | МР | 0 | 0 | 0 | · |
| `textPaddingY(31)` | М | М | 0 | 0 | 0 | · |
| `focusRingVisible(true)` | Р | Р | 0 | 0 | 0 | · |
| `textAlignment(END)` | Р | Р | 0 | 0 | 0 | · |
| `chevronVisible(true)` | МР | МР | 0 | 0 | 0 | · |
| `StyleKeys.TEXT_SIZE = 25` | МР | МР | МР | МР | 0 | 0 |
| `textGap(16)` | · | · | МР | · | 0 | · |
| `outerSize(30)` и отдельно `innerSize(11)` | · | · | · | · | 0 | · |

У `Checkbox.boxSize(24)` и `ToggleSwitch.labelGap(16)` изменились и размер, и команды. Это контрольные примеры работающих свойств. У базовой кнопки вертикальный отступ меняет естественную высоту, при фиксированных границах текст остаётся по центру.

### Почему значения теряются

| Область | Где обрывается путь | Решение |
|---|---|---|
| `Checkbox`, `RadioButton`, `ToggleSwitch` | [Button.measure](../../core/src/main/java/dev/sixik/unigui/widgets/interaction/Button.java#L912), `renderButtonText` (1065) и `renderFocusRing` (1146) заменены собственными методами в `Checkbox:263–365`, `RadioButton:242–328` и `ToggleSwitch:235–318`. Также теряются `chevronUp` и визуальный эффект `focusRingColor`. Первые три свойства `textPaddingX/Y` и `focusRingVisible` реально есть в XAML | Оставить поведение нажатия и фокуса, выделить рендер подписи и индикатора. Шеврон убрать из этих типов. Фокус рисовать общим проходом |
| `RadioButton` | [radioOuterSize/InnerSize/TextGap](../../core/src/main/java/dev/sixik/unigui/widgets/interaction/RadioButton.java#L336) передают значения полей как fallback. [WidgetStyles:127–131](../../core/src/main/java/dev/sixik/unigui/widgets/WidgetStyles.java#L127) всегда задаёт 12/6/4. Для 30/11/16 получено 12/6/4. Текст берётся из `richText()`, хотя `Button.applyTheme` готовит `styledRichText`. Это касается также tracking и transform текста | Явно заданные размеры сделать локальным слоем. Измерять и рисовать один и тот же подготовленный текст |
| `ScrollBar.idleThickness/hoverThickness` | [ScrollBar:438–448, 505–507](../../core/src/main/java/dev/sixik/unigui/widgets/interaction/ScrollBar.java#L438) и `WidgetStyles:111–114`. После сеттеров 11/17 чтение по NORMAL/HOVERED вернуло 3/6. `preferredThickness` управляет другой величиной | Развести толщину layout и толщину ползунка. Записывать явные значения в соответствующее состояние |
| `ToggleButton.checkedBackground/uncheckedBackground` | `ToggleButton:131–134` обновляет две копии. Обычная кнопка рисует `surface.background()`. Проверка с красным checked-цветом дала `r=1` у геттера и `r=0` у поверхности. `Checkbox:317` и `ToggleSwitch:345–348` используют эти значения как fallback | Перевести в `BACKGROUND_COLOR` для состояний. Нельзя удалять поля из базы, не переведя потребителей |
| `Button.backgroundVisible(false)` и `borderVisible(false)` | После `render` оба getter вернули `true`. `WidgetStyles.Button.DEFAULT:84–86` перезаписал оба флага в `SurfaceWidget:1235–1240` | Учитывать явное `false` так же, как локальный цвет |
| `TextWidget` и его потомки | [TextWidget:656–753](../../core/src/main/java/dev/sixik/unigui/widgets/display/TextWidget.java#L656) рисует собственные поля. Общего чтения `TEXT_SIZE`, `TEXT_COLOR`, `BACKGROUND_COLOR`, `BORDER_WIDTH` и `RADIUS` через `styleValue` нет. `renderer` использует отдельный путь | Объединить декорацию и типографику. Сохранить RichText, wrap, marquee, ellipsis и обрезку |
| `DockingRoot` | [render:1059](../../core/src/main/java/dev/sixik/unigui/widgets/docking/DockingRoot.java#L1059) минует `SurfaceWidget.render`. `renderDefaultRoot:2131` использует цвет, рамку и радиус напрямую. Не применяет `boxVisualEnabled`, texture/fit/tint/source/slice, shader, overlays и обычный `applyTheme` | Выбрать общий фон или сузить API до реально поддерживаемого. Сохранить отдельные проходы панелей, разделителей и drop preview |
| `Separator.StyleProperties`, `ProgressBar.StyleProperties`, `ScrollBar.StyleProperties` | `Separator:92–112` декларирует accent, border color/width и radius, рисует `color` и `thickness`. `ProgressBar:305–309,389` не читает объявленный `THUMB_COLOR`. `ScrollBar:417–422,577` не читает `ACCENT_COLOR` | Удалить обещания без потребителя. Списки констант сейчас расходятся с доступными ключами и в обратную сторону, например у `Box` нет `SLICE_BORDERS` |
| `MapMarker.selected/highlighted` | `MapMarker:165–210` сохраняет флаги и ставит `VISUAL`, но штатный фон и `styleState` их не используют | Подключить к состояниям или документировать как данные для пользовательского renderer |

### Где отсутствие чтения в render обманчиво

- `LinearBox.orientation/spacing` меняют `LayoutStyle` в `syncLayoutStyle:234`. `measure/arrange` читают уже direction, wrap и gaps. Обратной синхронизации нет. Смена spacing снова задаёт направление и `NOWRAP`. `backgroundTexture` и `backgroundShader` при ненулевом значении вызывают виртуальный `backgroundVisible(true)`, который включает поверхность.
- `SurfaceWidget.shaderParameters` хранит ввод для чтения и экспорта. `shaderParameter:408–444` раскладывает его в uniforms и `shaderTextures`. `TextWidget.marqueeSpeed` читается в `tick`. `Button.pressedPointerId` нужен для событий, `fittedRichText` и его кэш доступны custom renderer. `renderPhase` у списка и таблицы читают внешние обработчики.
- `Slider`, `ScrollBar`, `LoadingIndicator`, `ProgressBar`, `Splitter`, `TextInput` и `TextArea` выключают `boxVisualEnabled` в конструкторе. Это условная доступность. У первых четырёх стандартный вид строится из дорожки, заливки и других частей. Для поверхности требуется также разрешённая видимость соответствующего слоя. `TextInput:557–565`, `TextArea:726–735` и `Splitter:133–139` рисуют собственную заливку и рамку. При включении поверхности возможна повторная отрисовка. `TextInput` исключает часть случаев с текстурой и шейдером.
- `Surface.effectiveKind:442–447` выбирает явный kind либо shader → одиночную texture → color. `BACKGROUND_TEXTURE_GROUP` проверяется внутри ветки `TEXTURE` в `SurfaceWidget:1042–1052`. Одна группа без kind или одиночной текстуры сама в эту ветку не переводит.

## 3. Layout и кэши

Путь записи в [WidgetBase:1476–1524](../../core/src/main/java/dev/sixik/unigui/impl/widget/WidgetBase.java#L1476) проходит от `layout(Consumer)` или live `layoutStyle()` через callback к `LayoutStyleLegacyAdapter.toConstraints(style, previous)`. В обратную сторону `syncLayoutStyleFromConstraints` вызывается при создании. `resolveDesiredSize:842–844` использует `LayoutConstraints`. Родитель может ещё раз разрешить размеры из полного `LayoutStyle`.

| Группа полей `LayoutStyle` | Фактический читатель | Ограничение |
|---|---|---|
| width/height, min/max, aspectRatio | `SlotLayout`, `AbsoluteLayoutEngine`, `FlexStyleViews.LayoutStyleView`, частично legacy constraints | [LegacyAdapter:46–75](../../core/src/main/java/dev/sixik/unigui/api/layout/LayoutStyleLegacyAdapter.java#L46) оставляет старые пиксели для не-px и не-auto единиц. У пустого `Box` после ширины 90 и `width(SizeValue.percent(50))` прямой `measure` при доступных 1000 вернул 90. Это результат до размещения родителем |
| margin, marginAuto, alignSelf, flexGrow/Shrink/Basis, order | Родитель через `SlotLayout` и flex-движок | Не проверять только в исходнике ребёнка. Grow не обязан работать в стеке |
| flexDirection, flexWrap, gaps, alignItems, justifyContent, alignContent | `FlexBox`, `LinearBox`, `WrapPanel`, часть распределения в `GridLayoutAdapter` | Это параметры контейнера. У одиночного `Label` они всё равно видны в XAML |
| gridTemplate*, gridAuto*, gridColumn/Row и spans | `GridLayoutAdapter`, `GridBox` | Отделить шаблон контейнера от позиции ребёнка |
| position и insets | `AbsoluteLayoutEngine`, flex-адаптер | Зависит от способа размещения в родителе |
| padding | `AbsoluteLayoutEngine.contentBounds/contentContext`, адаптеры, `PanelWidget`, `TextWidget`, `VirtualListView` и др. | `TextInput:716,721` учитывает слева/справа с нижней границей. У `Button` без детей нет общего внутреннего отступа подписи |
| overflowX/Y, zIndex | `PanelWidget.renderChildren:317–335`, `ScrollView`, `ZOrder` | У панели любое отличие по одной оси от `VISIBLE` ставит прямоугольный clip по обеим. Не путать с `TextWidget.overflowMode` |
| horizontalAlignment, verticalAlignment | Слот, legacy adapter и constraints | `LayoutStyle.copyFrom:517–518` присваивает поля напрямую. `LayoutStyleSnapshot:11–50` их не содержит. Три оставшихся служебных поля обеспечивают уведомление об изменениях |

**Четыре ошибки на границе фаз** воспроизводятся без графического backend.

1. У `Button("Alpha")` выполнить `measureCached`, `clearInvalidation(ALL)`, задать inline `TEXT_SIZE=25` и вызвать `measureCached` с прежним контекстом. Кэш вернул 46 × 18. Прямой `measure` дал примерно 99,33 × 34. `WidgetBase.style:660–664`, `localStyle:1776–1784` и `UIContext.invalidateStyles:240–245` ставят только `VISUAL`. `measureCached:2144–2161` проверяет layout-флаг, размеры и scale. Состояние тоже может менять метрики.
2. При `transformOrigin(CENTER)` до размещения в `100 × 40` у `Box` pivot равен (50, 20), у `FlexBox` и `VBox` остался (0, 0). `LinearBox:225` и `FlexBox:75` пишут `mutableLayoutBounds().set` напрямую, обходя `WidgetBase.arrange:2230–2237`. Список остальных кандидатов даёт пустой `applyTransformOrigin` в таблице.
3. Дважды назначить `Box.localStyle("Box", new MutableStyle().renderer(...))` с разными callbacks и с `render` после каждой замены. Счётчики (2, 0) вместо (1, 1). [currentRenderStyleVersion:2463–2475](../../core/src/main/java/dev/sixik/unigui/impl/widget/WidgetBase.java#L2463) учитывает личность узла и версию локального стиля. Два разных объекта стиля могут иметь одну версию. Внутренний кэш `styleRenderOverride` остаётся валидным.
4. У листа с `rendererId` первый зарегистрированный renderer рисует ширину 10. Заменить его под тем же ID на renderer с шириной 5. Второй `renderCached` повторил 10, прямой `render` вызвал новый callback. `WidgetRenderRegistry.version()` проверяется внутри `styleRenderOverride:1923–1942`, до которого попадание во внешний кэш команд `renderCached:2337–2374` не доходит.

## 4. Как устроена отрисовка

Общего контракта `paint()/paintContent()` в `Widget` нет. Точки входа — `renderCached(RenderContext)` и `render(RenderContext)`. Одноимённый private `RenderToTexture.paintContent:774` обслуживает offscreen-цель. Ниже приведены действующие аналоги будущих методов.

| Реализация | Что происходит |
|---|---|
| `WidgetBase:2246` и `PanelWidget:300–337` | У базы тело пустое. Панель проверяет видимость, оборачивает отрисовку в opacity, делает clip, culling и z-order детей. `renderer(...)` сохраняется, но не вызывается |
| [SurfaceWidget:1004–1021](../../core/src/main/java/dev/sixik/unigui/widgets/containers/SurfaceWidget.java#L1004) | Проверка видимости → pushOpacity → custom visual. При успехе рисует детей и выходит. Иначе опциональный `renderSurface` → `renderContent` → popOpacity через finally. Базовый `renderContent` рисует детей. Потомок сам решает, делегировать ли ему |
| `Button:999–1011`, `Slider:352–358`, `ProgressBar:312–318`, `WindowWidget:1771–1777` | `applyTheme` может выполниться при measure, рендере поверхности и контента. Некоторые потомки повторно проверяют custom visual. При стабильном renderer первая проверка уже завершила проход. Это повторный lookup на штатном пути, а не обязательный двойной вызов callback |
| `TextWidget:734–744`, `TextureWidget:252–260` | Пустой текст без коробки и пустая текстура без previous texture завершают render до custom. Счётчик пустого `Label` равен 0, с текстом равен 1 |
| `ScrollView:744`, `CanvasWidget:79`, `WorldCanvas:1019`, `PostProcessingLayer:217` | Собственный обход, callback, слои или эффекты. Общий слот renderer игнорируется. Для `ScrollView` и `CanvasWidget` получено по 0 вызовов |
| `Sparkline:745`, `GraphView:620` | При `opacity(0.25f)` callback прочёл `opacityMultiplier() == 1`. У `Box` и `Button` получено 0,25. `Chart` наследует путь `Sparkline` |
| `VirtualListView:686–719`, `VirtualTableView:1137–1167,1271,1441`, `NodeGraph:2570–2598` | Два вызова вокруг элементов, для header/rows или фона/переднего плана. Список и таблица публикуют `renderPhase`. Для обеих проверено по два вызова. У графа одинаковая сигнатура по обе стороны контента |
| `TreeView:896–900,1006–1008`, `DatePicker:313–315,509–518`, `ColorPicker:615–617` | Renderer владельца повторно используется для отдельных частей. Дерево передаёт строку. Типизированный renderer дерева может не принять её. Эти точки нужны отдельно от замены всего виджета |
| `DockingRoot:1059–1075`, `WindowWidget:1759–1800`, `Tooltip:476–504` | Корень докинга сохраняет содержимое и служебные слои после custom. Окно при compact drag пропускает детей. Tooltip на стандартном пути выводит текст без общего обхода |
| `RenderToTexture:628–649`, `Scene3D:1268`, `CachedSubtreeWidget:100` | Сначала подготовка цели, затем вывод. Без backend используется прямой путь. Подмена финального изображения не равна подмене отрисовки внутри текстуры |

`renderChildWithInheritedTransform:2573–2581` проверяет видимость ребёнка, ставит transform и вызывает `child.renderCached`. Поэтому отсутствие проверки в прямом `render` ещё не доказывает утечку скрытого ребёнка через обычную панель. Отдельно тестировать корень, прямой вызов и кэш. У списка и таблицы popClip выполняется после callback без отдельного finally. Исключение callback способно оставить clip на стеке.

## 5. Каскад, копирование и состояния

### Что побеждает сегодня

У [WidgetBase.styleValue:1990–2025](../../core/src/main/java/dev/sixik/unigui/impl/widget/WidgetBase.java#L1990) и [SurfaceWidget.styleValue:1332–1376](../../core/src/main/java/dev/sixik/unigui/widgets/containers/SurfaceWidget.java#L1332) почти одинаковый код. Каждый следующий слой получает результат предыдущего как fallback.

```text
аргумент fallback → defaultStyle() → theme.styleFor(type, styleId, classes)
→ localStyle(type) от границы scope до родителя → свой localStyle(type) → свой inlineStyle()
```

- У `SurfaceWidget` флаг `themeEnabled(false)` исключает глобальную тему и её renderer. Сохраняются defaults, локальные таблицы и inline. `LinearBox:90–91` выключает тему и поверхность в конструкторе. Проверять наследников по одному, включая `TreeView` с его ключами строк.
- По умолчанию `type` равен простому имени runtime-класса. Селектор `Button` не применяется к `Checkbox` по Java-наследованию. `id` и `styleId` различаются. В `style(String)` строка без двоеточия и точки с запятой задаёт `styleId`, декларации дополняют inline через `putAll`. `styleClear` удаляет только inline и диагностику.
- `WidgetBase.localStyle:1794–1799` выбирает таблицу точного типа целиком, иначе `*`. Они не объединяются по ключам. В цепочке участвует ближайший предок с `styleScope(true)` включительно. Сам узел с флагом всё ещё видит вышестоящие таблицы из-за `current != this`. В пробе он получил родительский radius 8. Inline родителя не течёт к детям.
- [StylePack:518–556](../../core/src/main/java/dev/sixik/unigui/api/style/StylePack.java#L518) накладывает токены, fallback, binding или правило по имени типа, затем явный ID и подходящие селекторы в порядке объявления без повторения ID. Поздний селектор может перекрыть явный ID. `MutableTheme:94–99` применяет tokens перед стилем типа **или** fallback. `DefaultTheme.withTokens:242–255` кладёт активные токены поверх правил типа и отдельно обрабатывает опцию ComboBox. У `DefaultTheme.INSTANCE` токены пусты.
- `WidgetBase.customRender:1875–1878` сначала проверяет экземпляр. Для стилевого renderer `styleRenderOverride:1944–1956` запрашивает `RENDERER` с `state=null`, при пустом значении проверяет `StylePack.rendererIdFor`, затем local и inline. Роль проверяет реестр. Смена HOVERED сама по себе не выбирает иной renderer.
- `SurfaceWidget.applyTheme` записывает результат назад в mutable `Surface` и использует его как fallback следующего кадра. Явные флаги защищают часть полей от темы, но ancestor local и inline могут обойти защиту. У цвета и ширины рамки один `explicitBorder`, а у видимости и slice borders эквивалентной защиты нет. В пробе `Box.radius(3) → inline RADIUS=11 → render → styleClear → render` оставил 11. Источник значения уже потерян.

### Чем сейчас заменены BoxStyle, merge и copyWith

В Java-коде среза нет общего `BoxStyle`, `BoxStyle.merge` или `copyWith`. `Box.StyleProperties` содержит строки. `LayoutStyle.copyFrom` копирует полную раскладку, `Surface` хранит изменяемые параметры рисования, `MutableStyle` хранит декларации, `ResolvedStyle` представляет цепочку, `StylePack.copy()` копирует пакет.

| Операция | Что проверено |
|---|---|
| [MutableStyle.get:197–206](../../core/src/main/java/dev/sixik/unigui/api/style/MutableStyle.java#L197) | Внутри слоя сначала точное состояние, затем NORMAL, затем переданный fallback |
| [ResolvedStyle.get/values:86–108](../../core/src/main/java/dev/sixik/unigui/api/style/ResolvedStyle.java#L86) | `get` применяет fallback в каждом слое. `values` сливает карты независимо по состояниям. Если нижний слой даёт `HOVERED.radius=10`, а верхний `NORMAL.radius=2`, запрос HOVERED вернёт **2**. После `new MutableStyle().putAll(resolved)` тот же запрос возвращает **10** |
| `MutableStyle.putAll:148–157` и `StylePack.copy:130–186` | Оба перечисляют `values()`. `putAll` передаёт ссылки. Пакет отдельно копирует `MutableColor`, остальные значения передаёт по ссылке. `ThemeTokens.asStyle()` вычисляет ответы через `get` и не перечисляет их через `values` |
| `MutableStyle.put:93–104` | `put(RADIUS, null)` проходит проверку типа. `get` отдаёт fallback, `values()` выбрасывает `NullPointerException` в `Map.copyOf`. Для снятия декларации уже есть `remove` |
| `StyleTextParser:39–44`, [StylePackXml:453–461](../../core/src/main/java/dev/sixik/unigui/api/style/StylePackXml.java#L453) | Нет встроенных дескрипторов `COLOR_PICKER_SELECTION_COLOR`, `COLOR_PICKER_PLANE_BORDER_COLOR` и `COLOR_PICKER_SWATCH_BORDER_COLOR`. Typed API их читает, inline выдаёт диагностику, XML-запись пропускает. Проверено на пакете с единственным setter цвета выделения. Для `RENDERER` предусмотрен отдельный XML-атрибут `renderer` у определения, произвольный Java callback таким способом не сериализуется |

### Приоритеты состояний

`WidgetState` задаёт одно значение на запрос. Среди одновременно активных условий выбирается первое. Наличие значения enum не гарантирует, что конкретный виджет его запрашивает.

| Реализация | Порядок или особый путь |
|---|---|
| `WidgetBase:1805` и `SurfaceWidget:1294` | DISABLED → HOVERED → NORMAL |
| `Button:1206` | DISABLED → PRESSED → FOCUSED → HOVERED → NORMAL. В `renderStateBackground:1023` дополнительно проверяются pressed/hovered поверх поверхности, отдельно от выбора состояния |
| `ToggleButton:138`, `Checkbox`, `ToggleSwitch`, `RadioButton:277` | DISABLED → PRESSED → CHECKED → FOCUSED → HOVERED → NORMAL. `CheckboxState.INDETERMINATE` рисуется отдельно, `Checkbox:427` переводит его в unchecked для базового флага |
| `ToolButton:149` | DISABLED → CHECKED → приоритеты Button. Здесь checked выигрывает у pressed |
| `HoldButton:254`, `TextInput:444` и `TextArea:548` | Удержание включает PRESSED. Оба ввода после DISABLED проверяют FOCUSED перед HOVERED |
| `ExpandablePanel.HeaderButton:297` | При disabled/pressed делегирует базе, иначе выбирает только hover/normal |
| Части составных виджетов | `Checkbox:311–328` и `ToggleSwitch:271,345–356` смешивают несколько явных состояний. `VirtualListView:735–741` берёт CHECKED для выбранной строки и FOCUSED для активной. Дерево и таблица используют отдельные ключи цветов. `ThemeTokens` обрабатывает SELECTED, прямого запроса `WidgetState.SELECTED` в виджетах `core` нет |

## 6. Границы и повторная проверка

Аудит охватывает [core/src/main/java/dev/sixik/unigui](../../core/src/main/java/dev/sixik/unigui). Имена файлов и номера строк относятся к указанному срезу. Вне `core` просмотрены места наследования и переопределения для миграции. Сплошной анализ полей платформенных классов и визуальная проверка backend в игре не проводились.

Поиск по исходникам дополнен временным анализом деревьев `javac` с разрешением символов и перегрузок. Для каждого класса выбраны фактические реализации `measure`, `arrange`, `render`, `handle` и `tick`. Прослежены вызовы по `this` и `super` внутри цепочки наследования. Простая запись в поле не считается чтением. Доступ к объекту для его изменения считается чтением ссылки. Тела лямбд внутри методов могут дать лишнюю достижимость. Обход не раскрывает произвольные callback, method references, reflection, делегаты и отдельные объекты. Вызов сеттера, получение значения и реальное изменение кадра проверяются раздельно. Таблицы — снимок для ревизии, пустая ячейка не служит основанием для удаления.

Базовые проверки из корня проекта в PowerShell

```powershell
$u = 'core/src/main/java/dev/sixik/unigui'
rg -n 'class .*extends |implements Widget\b' "$u/widgets" "$u/impl" "$u/xaml"
rg -n 'void (measure|arrange|render|renderSurface|renderContent|paint|paintContent)\(' $u
rg -n 'renderCustomVisual\(|customRender\(|pushOpacity\(|renderChildren\(' "$u/widgets"
rg -n 'styleValue\(|styleState\(|themeEnabled\(|boxVisualEnabled\(' "$u/widgets"
rg -n '\b(dockPaneSeq|dragHeaderPointerId)\b' $u
rg -n '\bpart\b|Part\.' "$u/widgets/interaction/DatePicker.java"
rg -n '\bBoxStyle\b|\bcopyWith\(' -g '*.java'
Import-Csv docs/widget-api-audit/fields.csv | Where-Object { -not $_.readers }
Import-Csv docs/widget-api-audit/widgets.csv | Where-Object { $_.xaml -and -not $_.customRender }
```

Исходники `core` собраны отдельно через `javac --release 17`. JUnit Platform 1.11.4 выполнил 1 738 тестов `core`, все прошли. `SnapshotPropertyRoundTripTest` проверяет запись и повторное чтение, исключает `id` и не сравнивает кадр. Из 6 029 пар без `id` проверено 5 318, ещё 319 пропущены из-за отсутствия образца или изменения значения, 5 отклонены виджетом, 387 недоступны для записи в snapshot.

Прошли восемь отдельных self-test из `Minecraft/common` — `WidgetRendererContract`, `WidgetRenderCache`, `SurfaceVisual`, `LayoutEngine`, `LayoutInvalidation`, `LayoutTransition`, `ButtonPressRelease` и `HoldButton`. Для `LayoutEngineSelfTest` использован локально собранный `MinecraftZLayer` из модуля 1.12.2 на JDK 25. Новые пробы выше запускались отдельно, в тестовый набор проекта не добавлены.
