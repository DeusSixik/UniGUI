# План кастомизации виджетов UniGUI

Автор UI-пака должен уметь изменить оформление готового экрана мода, вплоть до замены визуальной структуры контрола, без изменения Java-кода мода. За ввод, значение, фокус и события по-прежнему отвечает сам контрол.

Первый проверяемый результат — два оформления одного `Slider`. В одном паке обычная дорожка, в другом текстурная рамка, анимированное заполнение и бегунок с текущим значением. Пак можно сменить во время работы. Значение, привязка к модели и управление с клавиатуры сохраняются.

В P0 реализованы [стили частей ползунка](#стили-частей-slider), [полос, кнопок и флажков](#полосы-кнопки-и-флажки), [выпадающего списка и дерева](#выпадающий-список-и-дерево) и [виртуальных представлений](#виртуальные-представления). Добавлены части [редактора кода](#редактор-кода) и [графа нод](#граф-нод). [Inspector объясняет выбор значения](#2-источник-значения-в-inspector) и открывает исходный атрибут или Setter в XAML. В P1 доступны [шаблоны Slider и Button](#4-controltemplate). Предыдущие изменения описаны в [справочнике по миграции](widget-api-reference.md) и [повторном аудите](widget-api-review/README.md).

## Порядок работ

| Этап | Что появится у автора интерфейса | Условие перехода |
|---|---|---|
| P0 | Оформление отдельных частей, объяснение каскада, просмотр состояний | Бегунок можно перекрасить в Inspector и узнать, какое правило победило |
| P1 | Шаблоны, привязки к контролу, эффекты | Обе версии слайдера работают с одним документом и одной моделью |
| P2 | Переменные, редакторы паков стилей и шаблонов | Оба оформления можно собрать, сохранить и повторно открыть через UI Editor |

Сначала провести один контрол через весь путь от загрузчика до редактора. После проверки на `Slider` переносить контракт на другие семейства. Для каждого этапа сохранить рабочий вариант без пользовательского оформления.

## P0. Части виджета и диагностика

### Стили частей Slider

Выберите один ползунок в Designer. В Inspector откройте группу **Thumb** и задайте **Knob Color**. Под полем первой строкой показано действующее значение, следующие строки перечисляют перекрытые объявления. Выберите **Preview state → HOVERED**, чтобы увидеть стиль при наведении. Вернитесь к **Live** для обычного ввода. Команда **Clear** в контекстном меню строки удаляет локальную настройку.

| Часть | Свойство Part | Ключ стиля | Атрибут Slider | Что меняется в `Slider.paintContent` |
|---|---|---|---|---|
| Track | color | track.color | trackColor | Цвет дорожки |
| Track | thickness | track.thickness | trackThickness | Толщина дорожки и заполнения, 0 означает автоматический размер |
| Fill | color | accent.color | fillColor | Цвет заполненной области |
| Thumb | color | thumb.color | knobColor | Цвет бегунка |
| Thumb | thickness | thumb.thickness | thumbThickness | Размер бегунка вдоль оси |
| Thumb | radius | thumb.radius | thumbRadius | Скругление бегунка |

Все шесть свойств влияют только на отрисовку. Размер контрола и область ввода сохраняются. Части используют состояние ползунка целиком. Поддержаны `NORMAL`, `HOVERED`, `FOCUSED`, `PRESSED`, `DISABLED` и допустимые сочетания. При захвате указателя действует `PRESSED`. Каждый ключ получает своё значение для текущего состояния.

Пример пакета стилей

```xml
<StylePack id="shop">
    <Style target="Slider" id="price">
        <Part name="Thumb">
            <Setter property="color" value="#FA9224"/>
            <Setter property="thickness" value="14"/>
            <State name="HOVERED+PRESSED">
                <Setter property="radius" value="5"/>
            </State>
        </Part>
    </Style>
</StylePack>
```

В Java то же правило скругления задаёт `style.putPart(StylePart.SLIDER_THUMB, "radius", WidgetState.HOVERED.and(WidgetState.PRESSED), 5f)`. В XAML экземпляра используйте `<Slider thumbRadius="4"/>`. Атрибут экземпляра перекрывает тему. Встроенный стиль Java `slider.style("thumb.radius: 3")` перекрывает оба слоя. Атрибут XAML `style="price"` выбирает идентификатор стиля из пакета.

В одном слое для одного ключа и состояния действует последнее объявление. При экспорте StylePack ключи известных частей группируются в `Part`.

Внешний контрол передаёт один список описаний в `TypeInfo.Builder.styleParts` и `StyleKeyRegistry.registerParts`. Каждый ключ должен иметь кодек, а каждый атрибут — свойство в схеме. Для просмотра состояний реализуйте `StylePart.Preview`. [Примеры и проверки](../core/src/test/java/dev/sixik/unigui/impl/widget/SliderPartsTest.java) включают перезагрузку темы и XAML/BAML.

### Полосы, кнопки и флажки

Эти части меняют отрисовку. Толщина дорожки и бегунка не меняет размер виджета и область захвата указателя. Для кнопок и флажка можно проверить цвет подписи, не меняя её текст, размер шрифта и отступы.

| Контрол | Часть и свойство | Ключ стиля | Атрибут XAML | Где применяется |
|---|---|---|---|---|
| ScrollBar, ProgressBar | Track.color | track.color | trackColor | Фон дорожки в `paintContent` |
| ScrollBar, ProgressBar | Track.thickness | track.thickness | trackThickness | Поперечный размер дорожки в `paintContent`. У ProgressBar меняется и заполнение |
| ScrollBar | Thumb.color | thumb.color | thumbColor, thumbHoverColor | Цвет бегунка в `syncHoverVisuals` и `renderedThumbColor` |
| ScrollBar | Thumb.thickness | thumb.thickness | idleThickness, hoverThickness | Толщина бегунка в `visualThickness` |
| ScrollBar | Thumb.radius | thumb.radius | thumbRadius | Скругление в `paintContent`. По умолчанию половина толщины |
| ProgressBar | Fill.color | accent.color | fillColor | Цвет сегмента в `renderedFillColor` |
| Button, ToggleButton, Checkbox | Background.color, Background.visible | background.color, background.visible | background, backgroundVisible | Базовая поверхность в `updateSurfaceStyle`. Явно заданные слои наведения и нажатия рисуются поверх неё |
| Те же три контрола | Label.color | text.color | textColor | Цвет подписи в `ButtonBase.applyTheme` |
| Те же три контрола | FocusRing.color | focus.ring.color | focusRingColor | Внешняя рамка в `renderFocusRing`. Нужны `focusRingVisible="true"` и фокус |
| Checkbox | Indicator.background | checkbox.background.color | uncheckedBackground | Заливка квадрата в `paintContent` |
| Checkbox | Indicator.color | checkbox.mark.color | checkedBackground | Цвет отметки или черты в `paintContent` |
| Checkbox | Indicator.shape | checkbox.mark.shape | markShape | Форма отметки в `renderMark`. Варианты DOT, SQUARE, CHECK и CROSS |

У `ScrollBar` вторая настройка цвета и толщины действует при `HOVERED` или `PRESSED`. Inspector помечает неактивное поле. В Designer сразу виден целевой вид бегунка, в Live сохраняются плавные переходы. У `ProgressBar` доступно состояние `INDETERMINATE` без нажатия. В предпросмотре сегмент расположен по центру, а реальное значение прогресса сохраняется.

У `Button` набор состояний совпадает с ползунком. У `ToggleButton` и `Checkbox` добавляется `CHECKED`. У флажка также есть `INDETERMINATE`, при котором видна черта. Одновременно выбрать оба состояния нельзя. Пример оформления флажка при фокусе

```xml
<StylePack id="shop">
    <Style target="Checkbox" id="stock">
        <Part name="Indicator">
            <Setter property="shape" value="CHECK"/>
            <State name="CHECKED+FOCUSED">
                <Setter property="color" value="#FA9224"/>
            </State>
        </Part>
    </Style>
</StylePack>
```

[Тесты отрисовки](../core/src/test/java/dev/sixik/unigui/impl/widget/ControlPartsTest.java) проверяют допустимые сочетания, команды рисования, сохранение XAML/BAML и возврат к реальному состоянию.

### Выпадающий список и дерево

В Designer выберите `ComboBox` с несколькими вариантами. В Inspector укажите **Preview part → Option**, введите номер строки от единицы и выберите **Preview state → CHECKED+HOVERED**. На Canvas появится список с выбранной для просмотра строкой. **Live** возвращает прежнюю видимость и позицию прокрутки. Значения `opened` и `selectedIndex`, события открытия и выбора остаются без изменений. Без слоя оверлея Designer временно показывает список внутри контрола.

У `TreeView` нумерация соответствует порядку видимых строк. Для просмотра **Expander** выбирайте ветку с дочерними узлами. Состояние стрелки совпадает с состоянием её строки. Реальный выбор, развёрнутость ветки и соседние строки сохраняются. Номер строки влияет только на предпросмотр. Атрибуты и правила стиля применяются ко всем подходящим строкам владельца.

| Контрол и часть | Свойства Part | Атрибуты экземпляра | Что рисуется |
|---|---|---|---|
| ComboBox.Header | background, textColor | headerBackground, headerTextColor | Фон и текст кнопки заголовка |
| ComboBox.Arrow | color | arrowColor | Встроенный шеврон заголовка. При заданном `headerIndicator` используется текст вместо шеврона |
| ComboBox.Popup | background | popupBackground | Фон панели списка в режимах INLINE и OVERLAY |
| ComboBox.Option | background, textColor | optionBackground, optionTextColor | Кнопка конкретного варианта. Выбранный вариант имеет флаг CHECKED |
| TreeView.Row | textColor, selectedTextColor, disabledTextColor | rowTextColor, selectedTextColor, disabledTextColor | Текст обычной, выбранной и недоступной строки |
| TreeView.Row | hoverColor, selectedColor, radius, iconColor | rowHoverColor, rowSelectedColor, rowRadius, rowIconColor | Подсветка, радиус пилюли и цвет значка. Выбор приоритетнее наведения |
| TreeView.Expander | color, shape | expanderColor, expanderShape | Шеврон CHEVRON или треугольник TRIANGLE у ветки |

Параметры в таблице меняют отрисовку без изменения размеров строки. В `ComboBox` правила владельца сохраняют его тему, локальные таблицы предков и границу `styleScope` после переноса списка в оверлей. При отсутствии правила действует собственное оформление дочерней кнопки или панели. Явные локальные настройки дочерней кнопки имеют приоритет. `optionHoverBackground` остаётся отдельным слоем подсветки.

```xml
<StylePack id="shop">
    <Style target="ComboBox" id="catalog">
        <Part name="Arrow"><Setter property="color" value="#FA9224"/></Part>
        <Part name="Option">
            <State name="CHECKED+HOVERED">
                <Setter property="background" value="#354887"/>
            </State>
        </Part>
    </Style>
    <Style target="TreeView" id="groups">
        <Part name="Expander">
            <State name="SELECTED+HOVERED">
                <Setter property="color" value="#FA9224"/>
            </State>
        </Part>
    </Style>
</StylePack>
```

В Java локальное значение задаёт `tree.partValue(StyleKeys.TREE_ROW_RADIUS, 6f)`. Передача `null` снимает его. Перечень ключей хранится в [StylePart](../core/src/main/java/dev/sixik/unigui/api/style/StylePart.java). [Тесты составных контролов](../core/src/test/java/dev/sixik/unigui/impl/widget/CompositePartsTest.java) проверяют отрисовку, смену темы, границу каскада, прокрутку и сохранение XAML/BAML.

### Виртуальные представления

В Inspector выберите **Preview part → Cell**. Справа от списка частей укажите номер строки модели, ниже в **Column** — номер отображаемого столбца. Нумерация в редакторе начинается с единицы, в Java — с нуля. Для **Header** вводится только номер столбца. В режиме сетки **Row** списка означает отдельный элемент.

При выборе состояния Canvas прокручивается к указанному элементу. **Live** восстанавливает исходную прокрутку. Просмотр не меняет реальный фокус, выбор, сортировку и документ. Если удаление или вставка сдвигает индекс просматриваемой записи, просмотр завершается. Сортировка таблицы сохраняет индекс модели.

| Контрол и часть | Свойства Part | Атрибуты экземпляра | Что рисуется |
|---|---|---|---|
| VirtualListView.Row | background | rowBackground | Фон под выделением и содержимым шаблона. Непрозрачный шаблон может скрыть фон |
| VirtualListView.Selection | color, focusColor | selectionColor, rowFocusColor | Заливка выбранного элемента и рамка активного элемента в фокусе |
| VirtualTableView.Header | background, hoverColor, textColor | headerBackground, headerHoverColor, headerTextColor | Фон шапки, подсветка и текст конкретного заголовка |
| VirtualTableView.Header | sortColor, sortShape | sortIndicatorColor, sortIndicatorShape | Цвет и форма маркера у отсортированного столбца |
| VirtualTableView.Row | background, alternateBackground, hoverColor | rowBackground, alternateRowBackground, rowHoverColor | Чередование строк по порядку отображения и подсветка при наведении |
| VirtualTableView.Selection | color | selectionColor | Заливка выбранной строки вместо обычного фона и подсветки |
| VirtualTableView.Cell | background, textColor, focusColor | cellBackground, cellTextColor, cellFocusColor | Фон поверх строки, текст и рамка активной ячейки. По умолчанию фон ячейки прозрачен |

Строки, выделение и ячейки поддерживают NORMAL, HOVERED, SELECTED, FOCUSED, DISABLED и допустимые сочетания. Заголовок поддерживает NORMAL, HOVERED и DISABLED. Наведение на ячейку подсвечивает её строку, а правило текста ячейки действует только под указателем. Предпросмотр **Cell** изолирован от соседей. Для просмотра всей выбранной строки используйте **Selection**. Размеры, отступы и области ввода сохраняются.

```xml
<StylePack id="shop">
    <Style target="VirtualListView" id="catalog">
        <Part name="Row">
            <State name="HOVERED"><Setter property="background" value="#254158"/></State>
        </Part>
    </Style>
    <Style target="VirtualTableView" id="offers">
        <Part name="Cell">
            <State name="FOCUSED"><Setter property="focusColor" value="#FF922C"/></State>
        </Part>
        <Part name="Selection">
            <State name="SELECTED+HOVERED"><Setter property="color" value="#354887"/></State>
        </Part>
    </Style>
</StylePack>
```

В Java `table.previewPart(StylePart.TABLE_CELL, 2, 1, WidgetState.FOCUSED)` показывает фокус во второй ячейке третьей строки. `table.clearPartPreview()` возвращает реальное состояние. [Тесты виртуальных частей](../core/src/test/java/dev/sixik/unigui/widgets/data/VirtualPartsTest.java) проверяют прокрутку, сортировку, смену данных и отрисовку без создания отдельного виджета на каждую ячейку.

### Редактор кода

`CodeEditor` и `XmlCodeEditor` поддерживают одинаковые части. В StylePack используйте имя фактического типа в `target`. Атрибуты меняют отрисовку и сохраняют размеры текста, отступы, номера строк и области ввода.

| Часть | Свойство | Ключ стиля | Атрибут XAML | Где применяется |
|---|---|---|---|---|
| Gutter | background | code.gutter.color | gutterColor | Фон полосы номеров в `renderLineNumbers` |
| LineNumbers | color | code.line-number.color | lineNumberColor | Номер строки и стрелка сворачивания |
| Selection | color | code.selection.color | selectionColor | Выделенный диапазон под текстом в `paintSelection` |
| Caret | color | caret.color | caretColor | Каретка в `TextArea.paintContent`. При отсутствии правила используется акцент |
| CompletionPopup | background | code.completion.background | completionBackground | Подложка строк и описания в `CodeCompletionList` |
| CompletionPopup | selectionColor | code.completion.selection | popupSelectionColor | Подсветка выбранной строки и строки под указателем |
| CompletionPopup | textColor | code.completion.text | completionTextColor | Текст варианта с сохранением собственного форматирования |
| CompletionPopup | detailColor | code.completion.detail | completionDetailColor | Детали справа и описание под списком |
| CompletionPopup | matchColor | code.completion.match | completionMatchColor | Совпавшие символы в подписи |

В Inspector у **LineNumbers** номер строки начинается с единицы. В Live состояние FOCUSED относится к строке каретки, HOVERED — к строке под указателем в полосе номеров. Для **Gutter** наведение действует на всю полосу. При выключенных номерах строк обе части скрыты. Для **Caret** предпросмотр показывает каретку без мигания. Для **Selection** используется текущее выделение или первая непустая строка в видимой области. Исходный текст, история правок, реальное выделение и фокус сохраняются.

**CompletionPopup** поддерживает NORMAL, SELECTED, HOVERED и SELECTED+HOVERED. Если окно закрыто, Designer рисует три примера в области редактора, без вызова провайдера и открытия настоящего окна. У открытого списка можно выбрать существующую строку. Вынесенный в оверлей список получает правила от редактора. Цвета токенов и диагностических отметок задаются отдельно.

```xml
<StylePack id="shop">
    <Style target="CodeEditor" id="source">
        <Part name="Gutter"><Setter property="background" value="#19364A"/></Part>
        <Part name="LineNumbers">
            <State name="FOCUSED"><Setter property="color" value="#7FC9FF"/></State>
        </Part>
        <Part name="CompletionPopup">
            <Setter property="background" value="#1F2436"/>
            <Setter property="matchColor" value="#FFB052"/>
            <State name="SELECTED"><Setter property="selectionColor" value="#634298"/></State>
        </Part>
    </Style>
</StylePack>
```

[Тесты редактора](../core/src/test/java/dev/sixik/unigui/widgets/interaction/CodeEditorPartsTest.java) проверяют реальные команды рисования, состояние в отдельном слое, возврат в Live, XAML и BAML.

### Граф нод

Встроенный тип `NodeGraph` описывает холст и его оформление. Хост добавляет ноды и соединения через Java. При сохранении XAML и BAML они остаются в модели хоста.

```xml
<NodeGraph height="200" canvasColor="#151F2D" gridColor="#2B3744" majorGridColor="#39485B"
           nodeBackground="#263649" portColor="#FFB452" wireColor="#FFB452" wireWidth="3"/>
```

В Inspector выберите **Preview part → Node**, номер **2** и **Preview state → SELECTED+HOVERED**. На пустом холсте появятся две демонстрационные ноды с проводом. В режиме **Live** образец исчезает. Он не участвует в обработке ввода, выделении, истории и сохранении. На заполненном графе ноды пронумерованы в порядке добавления. Для **Port** укажите номер ноды и номер порта, оба с единицы. Состояние меняется только у выбранного элемента. Атрибуты XAML задают оформление всей части.

| Часть | Свойство Part | Ключ стиля | Атрибут NodeGraph | Где применяется |
|---|---|---|---|---|
| Grid | background | graph.grid.background | canvasColor | Фон холста в `renderBackground` |
| Grid | color | graph.grid.color | gridColor | Основные линии в `drawGraphGrid` |
| Grid | majorColor | graph.grid.major-color | majorGridColor | Крупная сетка в `drawGraphGrid` |
| Node | background | graph.node.color | nodeBackground | Тело в `renderModularItem` или фон под содержимым в `paintChildren` |
| Node | borderColor | graph.node.border-color | nodeBorderColor | Рамка в `renderModularItem` и `renderForeground` |
| Node | shadowColor | graph.node.shadow | nodeShadowColor | Тень модульной ноды, кроме точек перенаправления |
| Port | color | graph.port.color | portColor | Маркер в `drawPort` и `renderForeground` |
| Wire | color | graph.edge.color | wireColor | Линия в `renderConnections` |
| Wire | width | graph.edge.width | wireWidth | Толщина в `renderConnections` до масштабирования |
| Selection | fill | graph.selection.fill | selectionBoxFillColor | Заливка прямоугольника выделения в `renderForeground` |
| Selection | borderColor | graph.selection.border | selectionBoxBorderColor | Рамка прямоугольника выделения |

Все свойства меняют только отрисовку. У **Grid** доступны NORMAL и DISABLED. **Port** дополнительно поддерживает HOVERED, **Wire** также SELECTED, а **Node** ещё и PRESSED при перетаскивании. **Selection** рисуется в NORMAL. Для обычной ноды с ошибкой или предупреждением цвет диагностики имеет приоритет над общей рамкой. Без правил сохраняются индивидуальные цвета нод и типов портов. Ширина провода ограничена 12 единицами, при нуле используется автоматическая толщина. Радиус попадания курсора от неё не зависит.

```xml
<StylePack id="graph">
  <Style target="NodeGraph" id="shop">
    <Part name="Node">
      <State name="SELECTED+HOVERED">
        <Setter property="borderColor" value="#FF9200"/>
      </State>
    </Part>
  </Style>
</StylePack>
```

[Тесты графа](../core/src/test/java/dev/sixik/unigui/widgets/graph/NodeGraphPartsTest.java) проверяют в том числе провод, который пересекает окно, когда обе ноды за его границами. [Тесты Inspector](../unigui-extensions/editor/src/test/java/dev/sixik/unigui/editor/ui/InspectorTypedEditorsTest.java) проверяют смену нод с разным числом портов и отмену правок.

### 1. Style Parts

- [x] Собрана [таблица частей P0](widget-api-review/style-parts.csv) на основе действующей схемы и реестра. В ней 13 типов, 44 части, 88 свойств, 90 атрибутов XAML и 60 разных ключей стиля. Для каждого свойства приведены точные сочетания состояний, влияние на раскладку и методы отрисовки.
- [x] Описать части в метаданных типа. Java, XAML, валидатор и Inspector должны получать имена и ограничения из одного источника. Дать внешним виджетам возможность объявлять собственные части.
- [x] Провести стили частей через существующие `StyleKey`, `WidgetState`, `StylePackXml` и механизм разрешения стилей. Для нарисованной примитивами части не создавать отдельный виджет только ради стиля.
- [x] Связать ключи частей с действующими свойствами `Slider`. Зафиксировать приоритет при одновременном задании обоих способов.
- [x] Сохранить порядок слоёв и выбор наиболее специфичного сочетания флагов внутри слоя. Проверить тему, таблицы предков, границу `styleScope`, собственные правила, локальные значения и сброс через `without`. Локальное оформление родителя не должно случайно переходить детям.
- [x] Определить состояния владельца для частей ползунка. Проверить нажатие, перетаскивание и возврат к реальному состоянию.
- [x] Разделить состояния заголовка, всплывающей панели, вариантов ComboBox и строк TreeView.
- [x] Обеспечить загрузку и сохранение правил. Для диагностики с именем файла передавать его в `StylePackXml.parseEditor(xml, registry, source)`.

Порядок расширения и текущий статус

| Семейство | Первые части | Особый случай |
|---|---|---|
| ✅ Slider, ScrollBar, ProgressBar | Track, Fill, Thumb | Объявлять только существующие части. Визуальная толщина и область захвата независимы |
| ✅ Button, ToggleButton, Checkbox | Background, Label, Indicator, FocusRing | Проверить сочетания CHECKED, FOCUSED, PRESSED и INDETERMINATE там, где они применимы |
| ✅ ComboBox, TreeView | Header, Arrow, Popup, Option, Row, Expander | Передавать стиль во всплывающий слой и различать состояния отдельных строк |
| ✅ VirtualListView, VirtualTableView | Row, Cell, Header, Selection | При прокрутке проверены кэш строк, кэш текста ячеек и возврат в Live |
| ✅ CodeEditor, XmlCodeEditor | Gutter, LineNumbers, Selection, Caret, CompletionPopup | Проверены подсветка, диагностика, выделение и отдельный слой подсказок |
| ✅ NodeGraph | Grid, Node, Port, Wire, Selection | Проверены отсечение, попадание в провода, отдельные порты и предпросмотр на пустом холсте |

### 2. Источник значения в Inspector

Нажмите строку под значением, чтобы раскрыть подробности. Первая строка показывает победившее правило. Ниже видны перекрытые значения, текущее состояние и причины пропуска других правил. Повторное нажатие сворачивает разбор. Подробности собираются по запросу через [WidgetBase.traceStyle](../core/src/main/java/dev/sixik/unigui/impl/widget/WidgetBase.java).

| Что показывает Inspector | Как это проверить |
|---|---|
| Local, Style, Inline | Local соответствует атрибуту экземпляра. Style показывает имя XAML-стиля, в котором находится применённый Setter. Inline задаётся на виджете из Java |
| Parent, Local * | У каждой таблицы сначала проверяется тип контрола, затем `*`. Поиск идёт от самого виджета к ближайшему предку и выше, включая узел с `styleScope` |
| Theme, Default | В StylePack явный `style` имеет приоритет над правилами селекторов. Для классов используйте `class` или `styleClass`. Стандартное значение применяется последним |
| inactive state, less specific | Набор флагов не подходит либо в том же слое есть более точное условие. При равном числе флагов действует порядок `WidgetState` |
| blocked by styleScope | Правило находится выше границы области. Тема остаётся доступна |
| requires class, requires styleId | В текущем селекторе отсутствует нужный класс или идентификатор |
| Binding | Показаны выражение и применённое значение. При ошибке проверьте наличие пути и тип источника |

В контекстном меню строки выберите **Go to** для перехода к атрибуту, селектору или значению Setter. Переход учитывает цепочку `BasedOn`. Объявления из Java и внешних тем не имеют позиции в открытом XAML.

**Clear** снимает локальное значение одним шагом истории. Если в именованном стиле задано `<Setter Property="thumbRadius" Value="{Binding radius}"/>`, бегунок снова получает радиус из модели. Прямая привязка открывается кнопкой в XAML. Явное отключение фона и отсутствие настройки различаются. В Java для сброса одного ключа поверхности используйте `button.boxStyle(button.boxStyle().without(StyleKeys.BACKGROUND_VISIBLE))`.

[Тесты каскада](../core/src/test/java/dev/sixik/unigui/impl/widget/StyleTraceTest.java) проверяют порядок слоёв, селекторы, границу области, сброс и доступность привязок для всех частей.

- [x] Для всех тринадцати контролов P0 показывать итоговое значение и подходящие объявления по убыванию приоритета, обновлять образцы и каналы RGBA при смене состояния.
- [x] Объяснять отклонённые правила и открывать объявления текущего XAML. Для внешних паков показывать идентификатор стиля. Навигация по файлам паков относится к StylePack Editor в P2.
- [x] Получать объяснение из того же кода, который разрешает стиль при отрисовке. Собирать подробности только по запросу Inspector.
- [x] Различать локальное значение, наследование, явное отключение и привязку. Сброс удаляет локальное объявление, сохраняет исходное выражение привязки и поддерживает undo/redo.

### 3. State Preview

- [x] Добавить в Inspector выбор части и допустимых состояний для выделенного контрола на Canvas. Поддержать составные состояния, в том числе `CHECKED+FOCUSED`, и заблокировать недопустимые комбинации.
- [x] Применять принудительное состояние только к выбранному экземпляру в Designer. Оно не меняет значение контрола, фокус, захват мыши, модель и сериализованный документ, не отправляет события.
- [x] При выходе из просмотра вернуть реальное состояние. Сравнить правило скругления при реальном нажатии и в предпросмотре.

**Приёмка P0 пройдена.** В [проверке переоткрытия пака](../unigui-extensions/editor/src/test/java/dev/sixik/unigui/editor/ui/InspectorTypedEditorsTest.java) меняется цвет бегунка только у первого из двух соседних слайдеров. После сохранения и загрузки проверены NORMAL, HOVERED и PRESSED. После Clear и повторного открытия значение в Inspector совпадает с цветом темы, который использует отрисовка. Второй ползунок сохраняет свой цвет.

## P1. Визуальная структура и эффекты

### 4. ControlTemplate

Шаблон можно задать в `Slider.Template` или `Button.Template`, а также в корне `StylePack` для всех экземпляров типа. Один пакет может содержать по одному шаблону каждого типа. Два готовых пакета для одного экрана — [Mint с числовой подписью](../core/src/test/resources/templates/mint.xml) и [Ember с узким бегунком](../core/src/test/resources/templates/ember.xml).

```xml
<Slider min="0" max="100" step="5" value="65" height="36">
  <Slider.Template>
    <ControlTemplate Target="Slider">
      <StackPanel>
        <Box Part="Track" height="8" radius="4" background="#334560"/>
        <Box Part="Fill" height="8" radius="4" background="#33D5BC"/>
        <Box Part="Thumb" width="42" height="26" background="#DCFFF8" radius="8">
          <Label text="{TemplateBinding value}" fontSize="13" color="#0D4940"
                 horizontalAlignment="center" verticalAlignment="center"/>
        </Box>
      </StackPanel>
    </ControlTemplate>
  </Slider.Template>
</Slider>
```

| Часть | Обязательность | Геометрия |
|---|---|---|
| Track | Да | Занимает всю длину оси. Поперечный размер задаёт шаблон либо толщина из стиля ползунка |
| Fill | Нет | Длина пропорциональна значению между min и max. Поперечный размер по умолчанию совпадает с Track |
| Thumb | Да | Центр совпадает с концом заполнения. Ширину и высоту задаёт шаблон, при auto применяются размеры ползунка |

Каждая часть располагается непосредственно в единственном корневом `StackPanel`. Порядок элементов задаёт порядок рисования. Внутри контейнеров частей можно размещать подписи, картинки и другое декоративное содержимое. Прямые дети без `Part` используют обычную раскладку StackPanel. У Slider нет отдельного слота пользовательского содержимого. Для вертикального ползунка минимум внизу. У крайних значений половина бегунка может выступать за границу, поэтому в примерах у родителя предусмотрены отступы.

Приоритет от высшего к низшему — явный Java-рендерер, рендерер из стиля, локальный шаблон, шаблон темы, штатная отрисовка. Литеральные цвета принадлежат виджетам шаблона. Чтобы бегунок реагировал на `knobColor`, задайте ему `background="{TemplateBinding knobColor}"`. Локальный шаблон можно снять через `slider.template(null)`. Для смены общего оформления используйте `ui.theme(StylePack.from(xml))` или `pack.sliderTemplate(SliderTemplate.parse(xml))` с отдельным элементом ControlTemplate. При отключённой теме доступен локальный шаблон.

- [x] Шаблон хранит только разметку. Каждый Slider получает собственные имена, дерево и подписки. XAML и BAML сохраняют локальную декларацию целиком. Визуальные дети темы не записываются в документ.
- [x] За положение бегунка, заполнение, фокус, захват указателя и события отвечает Slider. Подпись не перехватывает мышь.
- [x] Проверены приоритет рендереров, однократная отрисовка, clip, opacity и transform.
- [x] Замена дерева завершает перетаскивание и освобождает предыдущие подписки. Значение, фокус и двусторонняя привязка самого ползунка сохраняются.
- [x] Проверяются Target, корень, обязательные и повторные части, типы и прямое рекурсивное вложение Slider. Для горячей загрузки применяйте пакет только при успешном `StylePackXml.parseEditor`. Если создание экземпляра темы завершается ошибкой, сохраняется прежнее дерево, причина доступна в `slider.templateProblem()` и журнале.

#### Шаблон Button

```xml
<StylePack id="shop">
  <ControlTemplate Target="Button">
    <StackPanel>
      <Box Part="Background" background="{TemplateBinding background}" radius="8"/>
      <Label Part="Label" text="{TemplateBinding text}" color="{TemplateBinding textColor}"
             horizontalAlignment="center" verticalAlignment="center"/>
    </StackPanel>
  </ControlTemplate>
</StylePack>
```

Роли `Background` и `Label` необязательны. Порядок и геометрию определяет StackPanel. Кнопка сохраняет собственное измерение и учитывает размер шаблона. Захват указателя, клавиатурный ввод, клик и кольцо фокуса остаются у кнопки. Текст, шеврон и поверхность целиком задаёт разметка шаблона. Тема применяется только к точному классу `Button`. У `ToggleButton`, `ToolButton` и других наследников остаётся собственная отрисовка.

Для установки из Java используйте `pack.buttonTemplate(ButtonTemplate.parse(xml))`, где `xml` содержит один ControlTemplate. Вызов `button.template(null)` снимает локальный шаблон и возвращает оформление темы. При ошибке создания дерева темы прежнее дерево продолжает работать, а причина доступна через `button.templateProblem()`.

### 5. TemplateBinding

`{TemplateBinding value}` и `{TemplateBinding Path=value}` читают свойство владельца. Доступны числа `min`, `max`, `step`, `value` и флаг `enabled`. Получатель принимает соответствующий тип или строку. Целые значения в подписи выводятся без дробного нуля. Запись в модель остаётся обязанностью ползунка.

- [x] Односторонний доступ к перечисленным свойствам Slider с пересчётом только при изменении значения. Подпись создаётся как обычный Label внутри шаблона.
- [x] Сохранены данные мода через `Binding` и данные строки через `Item` внутри `VirtualListView.ItemTemplate`. Отписка проверена при смене темы и закрытии экрана.
- [x] Добавлены подпись владельца, типизированные цвета и правила вложенности. [Тесты кнопки](../core/src/test/java/dev/sixik/unigui/impl/widget/ButtonTemplateTest.java) проверяют смену состояния, управление, сохранение и закрытие экрана.

| Владелец | Свойства | Тип получателя |
|---|---|---|
| Button | `text` | Строка с текстом подписи |
| Button | `background`, `borderColor`, `textColor` | Цвет |
| Slider | `trackColor`, `fillColor`, `knobColor` | Цвет |
| Button и Slider | `enabled` | Логическое значение или строка |

Цвет читается с учётом текущего состояния. Внутри шаблона Slider допускается декоративная кнопка со своим шаблоном. Например, её `text="{TemplateBinding value}"` получает число от ползунка, а вложенный Label читает `{TemplateBinding text}` у кнопки. В шаблоне Button запрещены Button и его наследники. В обоих шаблонах запрещён Slider. Для вложенной кнопки нужно редактировать отдельный шаблон Button или её локальный XML.

[Регрессионные тесты](../core/src/test/java/dev/sixik/unigui/impl/widget/ControlTemplateTest.java) проверяют оба пакета, десять переключений и одно событие на нажатие. [JMH](../core/src/jmh/java/dev/sixik/unigui/widgets/interaction/SliderTemplateBenchmark.java) измеряет построение списка команд неподвижного и движущегося ползунка размером 320 × 36. Время работы графического бэкенда в этот замер не входит.

#### Замер шаблонов Slider

Сравнение первой реализации с версией, которая повторно использует размеры при неизменном состоянии. В сценарии `steady` значение равно 65. В `moving` оно меняется на каждом кадре от 0 до 100 по кругу. Обе версии прошли тесты на смену состояний и сброс размеров. В Java2D проверено переключение между Mint и Ember с сохранением позиции.

| Шаблон и сценарий | До, мкс/кадр | После, мкс/кадр | До, Б/кадр | После, Б/кадр |
|---|---:|---:|---:|---:|
| Ember steady | 0,413 ± 0,023 | 0,338 ± 0,013 | 208,007 | 0,006 |
| Mint steady | 0,575 ± 0,008 | 0,518 ± 0,001 | 208,010 | 0,009 |
| Ember moving | 0,716 ± 0,011 | 0,641 ± 0,042 | 320,012 | 112,011 |
| Mint moving | 1,236 ± 0,061 | 1,157 ± 0,066 | 1 736,021 | 1 584,019 |

Профиль JFR показал повторный поиск правил в `StylePack.matchingDefinitions` при чтении размеров. У неподвижного ползунка эти выделения устранены. Смена текста и размещение движущихся частей по-прежнему требуют памяти. Замер с одним fork характеризует локальную сборку. Для повторения из корня проекта в PowerShell

```powershell
./gradlew.bat :core:jmhJar
$jar = Get-ChildItem core/build/libs -Filter '*-jmh.jar' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
java -Xms256m -Xmx256m -jar $jar.FullName SliderTemplateBenchmark -f 1 -wi 3 -i 5 -w 400ms -r 400ms -prof gc
```

#### Замер шаблона Button

[ButtonTemplateBenchmark](../core/src/jmh/java/dev/sixik/unigui/widgets/interaction/ButtonTemplateBenchmark.java) измеряет построение команд одной кнопки 180 × 40 без графического бэкенда. В пакете нет селекторов и токенов. Вариант с шаблоном добавляет Box и Label с привязками фона, текста и цвета. В `changeState` состояние на каждой операции меняется между NORMAL и HOVERED. Сравниваются первая реализация шаблона и версия после устранения обходов пустых правил, копирования пустых классов стиля и создания итератора для упорядоченных детей.

| Сценарий | До, мкс/кадр | После, мкс/кадр | До, Б/кадр | После, Б/кадр |
|---|---:|---:|---:|---:|
| Обычная кнопка, покой | 0,211 ± 0,013 | 0,205 ± 0,004 | ≈0 | ≈0 |
| Шаблон, покой | 0,386 ± 0,029 | 0,337 ± 0,008 | 160 | ≈0 |
| Обычная кнопка, смена состояния | 1,597 ± 0,328 | 0,962 ± 0,017 | 3 609 ± 74 | 48 |
| Шаблон, смена состояния | 2,512 ± 0,272 | 1,978 ± 0,107 | 6 640 | 672 |

Локальный запуск на JDK 17.0.20.1, два отдельных процесса JVM, три итерации прогрева и пять измерений по 400 мс. Для повторения соберите JMH и выберите `$jar` как в предыдущем примере.

```powershell
java -jar $jar.FullName ButtonTemplateBenchmark -prof gc -f 2
```

### 6. Visual Effects

- [x] Добавлены линейный градиент, тень и свечение. Их можно менять в состояниях, теме, стиле родителя и локальном `BoxStyle`. В схеме эти атрибуты доступны у 45 типов на основе `SurfaceWidget`. В Inspector они редактируются текстом в группе Effects.
- [x] Определены порядок рисования, обрезка и поведение при дробном масштабе. Учитываются выступающие края при отсечении непосредственных детей панели.
- [x] Проверены пульсация, возврат к кэшу и запасной путь без постобработки.

Два готовых оформления одного Slider — [Aurora](../core/src/test/resources/templates/aurora.xml) и [Sunset](../core/src/test/resources/templates/sunset.xml). Отдельную поверхность можно оформить так

```xml
<Box radius="8" backgroundGradient="horizontal #247BFA #2DE1B7"
     shadow="0 4 6 #000000B0" glow="8 #33FFD587 1.5"/>
```

| XAML | Ключ StylePack | Значение |
|---|---|---|
| `backgroundGradient` | `background.gradient` | `horizontal` слева направо или `vertical` сверху вниз, затем два цвета |
| `shadow` | `surface.shadow` | Смещения X и Y, радиус мягкого края и цвет |
| `glow` | `surface.glow` | Радиус, цвет и необязательный период в секундах. Ноль или отсутствие периода даёт постоянное свечение |

Цвет задаётся как `#RRGGBB` или `#RRGGBBAA`, расстояния измеряются в логических единицах. Значение `none` отключает отдельный эффект. Удаление атрибута, `box.glow(null)` или `BoxStyle.without(StyleKeys.GLOW)` возвращает наследование. Типы значений для Java описаны в [SurfaceEffects](../core/src/main/java/dev/sixik/unigui/api/style/SurfaceEffects.java).

**Порядок рисования.** Тень и свечение лежат за заливкой. Градиент заменяет цвет, затем идут текстура или шейдер, дополнительные слои, рамка и содержимое. При отсутствии настройки видимости эффект включает фон. Явные `backgroundVisible="false"` и `backgroundKind="none"` скрывают весь фон вместе с эффектами. Пользовательский renderer заменяет стандартную поверхность.

**Границы и анимация.** Радиус градиента ограничен половиной меньшей стороны. Масштаб определяет число сечений и плотность мягкого края, до 24 заливок на ореол. Раскладка и область ввода сохраняются. Обрезка предка действует и на эффекты. При отсечении контейнера целиком выступающие края его потомков отдельно не обходятся. Пульсация выставляет только `VISUAL` для перерисовки в режиме `ON_DIRTY`. После остановки снова используется кэш команд и текстура `RenderToTexture` в режиме `ON_CHANGE`.

**Поддержка бэкендов.** Три эффекта используют обычные команды `MESH` и `ROUNDED_RECT` без промежуточных текстур. Мягкие края имитируются вложенными заливками. Маски и размытие слоя или сцены в API поверхности пока не добавлены. Для них проверен путь постобработки по исходникам. В Minecraft common (legacy и 26) он использует две цели рендера, layer и ping. В GTNH 1.7.10 и Cleanroom 1.12.2 нужны рабочие framebuffer и шейдеры. При отсутствии поддержки [UiPostEffectRenderer](../core/src/main/java/dev/sixik/unigui/api/posteffect/UiPostEffectRenderer.java) рисует исходный слой напрямую. Снимки Java2D также обходятся без постобработки. Для двух RGBA8-текстур 1920 × 1080 потребуется около 15,82 МиБ, при удвоении обеих сторон 63,28 МиБ. Это расчёт объёма цвета без глубины, копии сцены и затрат на дополнительные проходы.

**Проверки.** [SurfaceEffectsTest](../core/src/test/java/dev/sixik/unigui/impl/widget/SurfaceEffectsTest.java) проверяет XAML, BAML, StylePack, каскад, альфа-канал, обрезку и смену ориентации слайдера. [SurfaceGradientSnapshotTest](../unigui-app/demo/src/test/java/dev/sixik/unigui/demo/snapshot/SurfaceGradientSnapshotTest.java) проверяет пиксели на швах треугольников при масштабе 1,5.

**JMH.** Сравнение первой реализации эффектов с версией после кэширования стилей при отсечении. JDK 21, один поток и один fork. В первых двух строках измерены tick и запись команд для поверхности 240 × 40 при масштабе 1,5 с тенью, градиентом и свечением. В последней строке измерено отсечение 128 дочерних Box без эффектов при пустой теме. Время GPU в замер не входит.

| Сценарий | До, мкс/кадр | После, мкс/кадр | До, Б/кадр | После, Б/кадр |
|---|---:|---:|---:|---:|
| Постоянное свечение | 0,815 ± 0,019 | 0,903 ± 0,009 | 32,028 | 0,031 |
| Период 1,5 с | 1,582 ± 0,021 | 1,692 ± 0,110 | 0,057 | 0,060 |
| Отсечение 128 карточек | 4,896 ± 0,035 | 2,427 ± 0,068 | 26 624,220 | 0,108 |

JFR выявил повторный поиск правил в `StylePack.matchingDefinitions` для невидимых детей и создание итератора в `StylePack.version` для пустой темы. После исправления отсечение ускорилось примерно вдвое. В этом прогоне статичный кадр занял на 0,088 мкс больше. Для повторения измерения

```powershell
./gradlew.bat :core:jmhJar
$jar = Get-ChildItem core/build/libs -Filter '*-jmh.jar' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
java -Xms256m -Xmx256m -jar $jar.FullName SurfaceEffectsBenchmark -f 1 -wi 3 -i 5 -w 400ms -r 400ms -prof gc
```

**Приёмка P1.** Загрузить два пакета с разными шаблонами одного слайдера. Сравнить мышь, клавиатуру, фокус, крайние значения, число событий и двустороннюю привязку модели. После десяти смен шаблона одно действие по-прежнему вызывает одно изменение значения. Испорченный пакет не ломает открытый экран.

## P2. Редактирование без Java

### 7. Style Variables

- [x] Добавлены типизированные ресурсы цвета, размера и идентификатора текстуры или шейдера. Ссылки на `ThemeTokens` и пользовательские ключи работают в XAML, Setter, состояниях, частях и шаблоне Slider.
- [x] Inspector показывает исходную ссылку и вычисленное значение. Проверяются отсутствующие ключи, циклы и несовместимые типы. Ссылки сохраняются при экспорте StylePack и снимках XAML/BAML. При выносе виджета в компонент копируются и зависимости его ресурсов.

В [примере Palette](../core/src/test/resources/templates/palette.xml) заливка и бегунок используют один цвет `Accent`, а дорожка и заливка делят размер `Thickness`. Для штатного Slider те же переменные можно применять к частям через Setter.

```xml
<StylePack id="shop" xmlns:x="https://unigui.dev/xaml">
  <StylePack.Resources>
    <x:Color x:Key="Accent">#41DCC0</x:Color>
    <x:Color x:Key="Ink">{StaticResource Accent}</x:Color>
    <x:Size x:Key="Corner">{StaticResource Theme.shapes.radiusMd}</x:Size>
    <x:Resource x:Key="Paper">shop:paper</x:Resource>
  </StylePack.Resources>
  <Style id="slider" target="Slider">
    <Part name="Thumb">
      <Setter property="color" value="{StaticResource Ink}"/>
      <Setter property="radius" value="{StaticResource Corner}"/>
      <State name="HOVERED">
        <Setter property="color" value="{StaticResource Hover, Fallback=#83EED9}"/>
      </State>
    </Part>
  </Style>
  <Style id="card" target="Box">
    <Setter property="background.texture" value="{StaticResource Paper}"/>
  </Style>
</StylePack>
```

| Объявление | Допустимые значения и получатели |
|---|---|
| `x:Color` | Цвет `#RRGGBB` или `#RRGGBBAA` для свойств цвета |
| `x:Size` | Конечное число в логических единицах для свойств Float и SizeValue |
| `x:Resource` | Идентификатор текстуры или шейдера. Формат проверяет конвертер получателя |
| `x:String` | Сохранена обычная подстановка текста с разбором на стороне свойства |

**Область видимости.** Поиск начинается в ближайшем словаре `Resources`, затем идёт к предкам, внешнему словарю пакета и токенам. Внутри типизированного объявления ссылка вычисляется в области самого объявления. Можно сослаться на ключ, объявленный ниже. Локальный `Accent` в шаблоне меняет прямую ссылку на него. Внешний `Ink` при этом по-прежнему берёт `Accent` из пакета.

**Токены и запасное значение.** Доступны цвета `Theme.colors.*`, размеры `Theme.shapes.*`, `Theme.spacing.*` и размеры шрифта `Theme.typography.bodySize`, `smallSize`, `titleSize`. Имена совпадают с методами групп [ThemeTokens](../core/src/main/java/dev/sixik/unigui/api/style/ThemeTokens.java). Без переданного набора прямая ссылка на известный токен читает стандартное значение группы. Для отсутствующего ключа можно указать литерал или другую ссылку в `Fallback`. Несовместимый тип или цикл приводит к диагностике даже при наличии запасного значения.

```java
var pack = StylePack.from(xml).tokens(tokens);
ui.theme(pack);
pack.variable("Accent", "#FF9966");
String saved = StylePackXml.toXmlString(pack);
```

**Обновление.** При вызове `variable` или `tokens` пакет сначала проверяет зависимые Setter и оба шаблона. При успехе обновляются связанные стили и деревья оформления. Ошибка сохраняет действующий пакет. Прямая запись литерала через `MutableStyle.put` снимает ссылку только у изменённого ключа и состояния. В XML остаются имена токенов, сам Java-набор `tokens` нужно передать при повторной загрузке.

**Отдельный документ.** Для доступа к словарю пакета передайте `LoadOptions.strict().resources(pack.resources())` в `Xaml.load` и те же настройки в `new DocumentValidator(schema, options)`. В обычном XAML `StaticResource` вычисляется при загрузке. После изменения внешнего словаря такой документ нужно загрузить повторно с актуальным снимком. При сохранении внешние объявления остаются в пакете. Для локального словаря достаточно, например, `Box.Resources`.

**Проверки.** [StyleVariablesTest](../core/src/test/java/dev/sixik/unigui/xaml/StyleVariablesTest.java) покрывает каскад, ошибку обновления, XAML/BAML, экспорт и копирование пакета. [InspectorTypedEditorsTest](../unigui-extensions/editor/src/test/java/dev/sixik/unigui/editor/ui/InspectorTypedEditorsTest.java) проверяет ссылки, значения, сброс и отмену. [WidgetExtractionTest](../core/src/test/java/dev/sixik/unigui/xaml/WidgetExtractionTest.java) проверяет перенос зависимостей в компонент.

### 8. StylePack Editor

- [x] В режиме Styles можно выбрать пакет, тип и класс, скопировать правило, поменять свойство части в конкретном состоянии и вернуть наследование.
- [x] Добавлены поля цвета, текстур, UV, Nine-Slice, слоёв, входов шейдера и эффектов. Тема действует в Canvas и Play. Проверена смена разрешения, GUI Scale и UI Scale.
- [x] Проверены импорт, экспорт, отмена, повтор, запись на диск, повторная загрузка и сохранение соседних правил в формате StylePack.

**Начало работы.** Откройте экран или компонент и выберите Styles. В верхней строке выберите `Document styles` для локальных стилей XAML либо пакет из `styles/*.xml`. Рядом находятся undo/redo, создание или импорт пакета, сохранение и копирование XML. Пакеты также можно открыть через Content Browser. Создание и импорт собраны в одном действии, имя файла можно задать перед подтверждением.

Редактор пакета разделён на вкладки **Rules**, **Variables** и **Templates**. На Rules выберите правило из списка. При первом открытии редактор старается подобрать правило для выделенного виджета. `Edit` меняет тип и класс текущего правила, `Duplicate` копирует его состояния и события, `New rule` начинает пустое правило. Если список пуст, форма создания открывается сразу. В блоке `In this rule` выберите свойство, чтобы перейти к нему в редакторе.

Выберите часть и состояние, затем задайте значение и нажмите Apply. Reset убирает объявление выбранного ключа и состояния. Локальные атрибуты виджета сохраняют приоритет над темой. В подсказке показывается перекрытие локальным значением. Для Widget доступны ключи общего реестра, для части список ограничен её контрактом. Общий реестр может содержать свойства, которые выбранный контрол не читает. Именованные значения создаются и редактируются на вкладке Variables. В значении можно использовать `{StaticResource Accent}`.

Для проверки выберите соответствующий виджет в Canvas. Редактор предлагает начать правило для выделенного типа и позволяет применить к совместимому виджету существующее именованное оформление XAML. Выбранное состояние показывается на Canvas. Для повторяющихся частей используется первый доступный элемент. При уходе из Styles принудительное состояние снимается. Выбор пакета в редакторе не подключает его автоматически в коде мода.

В Templates редактируются именованные шаблоны и их визуальные элементы. Общие действия вкладок и контекст выбора виджета доступны в том же оформлении, что и Rules. Для нового пакета укажите имя файла, а для импорта вставьте XML из буфера. Без имени редактор использует id из пакета. Существующий файл при импорте сохраняется.

**Сохранение.** В режиме редактирования пакета `Ctrl+Z`, `Ctrl+Y` и `Ctrl+S` работают с пакетом. История хранит до 50 правок каждого открытого пакета. Save All и экспорт архива проекта включают файлы стилей. В редакторе без папки используйте Copy XML. Неприменённый текст в поле является черновиком. Неудачная проверка Apply сохраняет прежнюю тему и историю. Внешнее изменение файла с несохранёнными правками попадает в список конфликтов проекта.

**Проверки.** [StylePackEditorTest](../unigui-extensions/editor/src/test/java/dev/sixik/unigui/editor/ui/StylePackEditorTest.java) проверяет команды панели, выбор состояния, смену масштаба в Canvas, изоляцию Play, ввод неверного XML, сохранение ссылок, обновление с диска и экспорт архива. На снимке Java2D у двух слайдеров общий цвет заполнения. Принудительный HOVERED меняет только бегунок выбранного слайдера.

**JMH.** Одна операция — проверка доступности Save, Undo и Redo при открытом сохранённом StylePack с комментарием 64 КиБ. Сравнение первой версии панели и версии после исправления на JDK 21.0.12.1 и JMH 1.37, один поток, один fork. JFR показал декодирование XML в `Project.text` при проверке команды Save. Теперь проект сравнивает снимки байтов, а адресат команд меняется при выборе пакета или режима.

| Реализация | нс/операцию | Б/операцию |
|---|---:|---:|
| До | 6 499,621 ± 1 032,952 | 66 088,110 ± 0,018 |
| После | 13,980 ± 0,117 | ≈ 0,0001 |

Это время трёх проверок команд. Отрисовка редактора, загрузка документа и запись XML в замер не входят. Отдельный запуск [включённого в проект бенчмарка](../unigui-extensions/editor/src/jmh/java/dev/sixik/unigui/editor/ui/StyleCommandsBenchmark.java) через Gradle с JMH 1.36 использует пакет, открытый из архива. Результат 26,834 ± 0,247 нс и ≈ 0,0001 Б на операцию.

```powershell
./gradlew.bat :editor:jmhJar
$jar = Get-ChildItem unigui-extensions/editor/build/libs -Filter '*-jmh.jar' | Sort-Object LastWriteTime -Descending | Select-Object -First 1
java -Xms256m -Xmx256m -jar $jar.FullName StyleCommandsBenchmark -f 1 -wi 3 -i 5 -w 400ms -r 400ms -prof gc
```

### 9. Template Editor

- [x] Отдельный просмотр шаблонов Slider и Button на Canvas. Дерево показывает виджеты, назначения частей, слоты и свойства владельца, доступные для `TemplateBinding`.
- [x] По две заготовки для каждого типа, замена ветви, добавление и удаление содержимого, порядок отрисовки, возврат к штатному виду. При ошибке выбирается узел и, если диагностика указывает на атрибут, соответствующее свойство.
- [x] Два независимых экземпляра с разными начальными значениями проверены в XAML и BAML. Проверены сохранение, повторное открытие и экспорт.

**Как открыть.** В Styles выберите XML-пакет или создайте его через New, затем нажмите Edit control template. Выберите тип в Target. Для Button на Canvas появятся две кнопки с разными подписями, для Slider — два интерактивных ползунка с начальными значениями 25 и 75, диапазоном от 0 до 100 и шагом 5. Их можно перетаскивать и изменять стрелками клавиатуры. Back to style rules возвращает экран. Образцы и их значения не записываются в проект.

1. У Slider доступны Numbered с числовой подписью и Compact с узким бегунком. У Button выберите Filled с заливкой или Outline с рамкой. Default удаляет только шаблон выбранного типа. Остальные правила и переменные сохраняются.
2. Выберите узел в Visual tree. Для прямого ребёнка StackPanel назначьте роль или Decoration. У Slider обязательны Track и Thumb, Fill добавляется по желанию. У Button доступны Background и Label. Если роль занята, узлы меняются ролями. Move up и Move down меняют порядок отрисовки.
3. Группа Assigned показывает заданные атрибуты. Для остальных выберите категорию. В Owner доступны только [совместимые свойства владельца](#5-templatebinding). Выберите путь и нажмите Apply. Clear снимает атрибут.
4. В Content выберите прямых детей или именованный слот. Add child добавляет виджет, Replace branch заменяет всю ветвь с сохранением роли и общих атрибутов, Remove удаляет ветвь. Исправления можно отменять через историю пакета.
5. При ошибке Draft показывает причину. Canvas и сохранение продолжают использовать последнюю корректную версию. Исправьте свойство или нажмите Discard draft. Переключатель XAML / BAML компилирует и повторно читает пакет и образцы в памяти. В проекте остаётся редактируемый XML.

**Подключение к экрану.** Кнопка Copy style to this screen создаёт отдельную копию выбранного пакета в `styles/screens/<имя экрана>.xml` и открывает её для правок. Для `screens/menus/shop.xaml` это `styles/screens/menus/shop.xml`. Если файл уже есть, Open screen style открывает его без перезаписи. Изменения исходного пакета после копирования в эту копию не переносятся. Чтобы снять оформление, удалите копию через Content Browser. Сохраните проект или экспортируйте архив.

При открытии окна через `UiPacks.screen` или `UiMods.screen` выбранный по пути пакет становится темой контекста этого окна. При загрузке без окна словарь участвует в разрешении ресурсов. Для собственного контекста тему можно получить через `AssetPack.screenStyle(name)`. Обычные файлы в `styles/` остаются библиотекой. Порядок загрузки модов и код бэкендов не менялись.

**Приёмка P2 пройдена в тестах редактора и демо.** [StylePackEditorTest](../unigui-extensions/editor/src/test/java/dev/sixik/unigui/editor/ui/StylePackEditorTest.java) проверяет оба варианта, привязки, ввод, слоты, ошибочный черновик, историю и повторное открытие проекта. [DemoShopModTest](../unigui-app/demo/src/test/java/dev/sixik/unigui/demo/mod/DemoShopModTest.java) создаёт оба шаблона в панели, экспортирует оформление поверх пака мода и проверяет цвет кнопки покупки в обычном состоянии и при наведении, а затем изменение баланса. У демо-магазина нет собственного Slider. Оба ползунка проверяются на отдельном Canvas. В архиве сохраняются состояния, переменные и оба шаблона. Исходный экран, строка товара и Java-код мода остаются прежними.

## Проверки перед выпуском

- [x] **Core.** [ControlCascadeTest](../core/src/test/java/dev/sixik/unigui/impl/widget/ControlCascadeTest.java) сравнивает результат Inspector с отрисовкой Button и Slider при поочерёдном снятии inline, свойств экземпляра, локальной таблицы, точного и общего правила родителя. Проверены составные состояния, граница `styleScope`, обе встроенные темы и отключение Java-рендерера у четырёх типов контролов.
- [x] **Смена темы.** [ThemeInvalidationTest](../core/src/test/java/dev/sixik/unigui/impl/widget/ThemeInvalidationTest.java) проверяет повторное измерение после удаления или замены правила, сброс fallback и обновление поверхности при замене темы. Раньше удаление правила с одной декларацией могло оставить прежнюю версию кэша. Теперь при отключении стиля его версия учитывается в счётчике темы, а контекст при смене темы продолжает отсчёт с предыдущей версии плюс один.
- [x] **Шаблоны.** [TemplateLifecycleTest](../core/src/test/java/dev/sixik/unigui/impl/widget/TemplateLifecycleTest.java) проверяет диагностику ошибочной разметки в пакете и локальном слоте, переход от локального дерева к теме, отказ загрузки, восстановление и отписку при закрытии экрана в XAML и BAML.
- [x] **Canvas и Play.** [UiEditorInteractionTest](../unigui-extensions/editor/src/test/java/dev/sixik/unigui/editor/ui/UiEditorInteractionTest.java) сравнивает границы элементов при разрешении 1920 × 1080, GUI 2 и UI Scale 1, 1.25, 1.75 и 2.25. Проверены нажатие кнопки с шаблоном, выбор пункта ComboBox, прокрутка таблицы на 10 000 строк и отрисовка одной видимой ноды из 500. В Play дополнительно проверены снимки Java2D. [UniGuiDemoStyleTest](../unigui-app/demo/src/test/java/dev/sixik/unigui/demo/UniGuiDemoStyleTest.java) проверяет возврат рамки и подписи кнопки DestinyLike после переключения на тему галереи и обратно.
- [x] **Запуск из Canvas.** Play центрирует копию в режиме Fit, Stop возвращает сохранённый вид Designer. Полноэкранный режим сохраняет верхнюю панель и состояние работающего UI. Проверены переходы между режимами, смена документа, захват ползунка и колесо. Внутри рамки координаты указателя учитывают обратное преобразование камеры. [Тесты маршрутизации](../core/src/test/java/dev/sixik/unigui/api/input/PointerInputRootTest.java) проверяют вложенные рамки, всплытие события и отмену.
- [ ] **Клиент Minecraft.** Сопоставить те же сцены с Canvas и Play при UI Scale 1, 1.25, 1.75 и 2.25. Проверить кастомные кнопки демо, положение списка и выбор строки, таблицу и большой граф.
- [ ] **Производительность.** Сравнить JMH до и после на одинаковых сценах с `-prof gc`. Отдельно измерить время и байты на кадр в покое, при наведении, смене темы и прокрутке. Проверить, что отключённый Inspector не собирает историю разрешения стилей.
- [ ] **Документация.** Опубликовать перечень доступных частей по типам, правила приоритета, пример двух паков и руководство по переходу для авторов собственных контролов. Повторить [инвентаризацию свойств](widget-api-review/properties.csv).
