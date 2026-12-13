# План: UI Editor как инструмент для модов

Цель: редактор перестаёт быть демо. Мод отдаёт свой интерфейс по умолчанию и описывает, какие данные и действия у
него есть; игрок или автор сборки меняет вид этого интерфейса в редакторе и кладёт изменения в свой пак, не трогая мод.
Пример на всём плане — магазин в духе `SDM Shop`: мод даёт список товаров и баланс, интерфейс показывает их как угодно, а
покупку отправляет мод.

## Что уже есть

- **Паки модов.** Мод кладёт пак в `uipacks/` рядом с `assets/` (`ModPacks`) или ставит его из jar
  (`PackLibrary.bundled`). Пак игрока с тем же пространством имён заменяет пак мода целиком (`UiPacks`).
- **Контракт виджета.** `Param` (вход), `Var` (своя переменная), `Event` In/Out, функции графа, структуры
  (`Contract`, `Struct`). С Java виджет говорит через `ComponentInstance`: `set`, `onEvent`, `send`.
- **Открытие экрана**: `UiPacks.open("shop:main")`. Данные и обработчики к открытому экрану подключить неудобно:
  `LoadedScreen` не отдаёт `ComponentInstance` корня.
- **Настройки** `config/unigui/settings.xaml` (`UiSettings`) — ключ-значение, редактор их пока не использует.
- **Цвета папок** пишутся в `.folder-colors` проекта сразу после правки (сделано в этой же правке).

## Целевая модель

- **UI мода** — пространство имён мода (`sdm_shop`) и его **контракты экранов**: что экран получает от мода и что
  мод ждёт от экрана. Контракт мод объявляет в Java; разметку по умолчанию кладёт паком.
- **Закреплённые члены.** Члены контракта из Java видны в редакторе с замком: их нельзя удалить, переименовать и
  сменить им тип, но можно менять значение по умолчанию, описание, категорию и, где это имеет смысл, реализацию.
- **Слои паков.** Пак игрока может содержать только изменённые файлы. Экран ищется сначала в паке игрока, затем в паке
  мода. «Reset to Default» возвращает файл к версии мода.
- **Редактор открывается командой** `/unigui editor [project]`. Без имени первый экран — библиотека: свои проекты,
  создание нового, UI модов, которые можно настроить, установленные паки.

```java
// Мод при запуске клиента
UiContract shop = UiContract.screen("sdm_shop:shop")
        .struct("Product", s -> s
                .field("id", "string").field("title", "string")
                .field("price", "int").field("icon", "resource"))
        .param("Products", "list:struct:Product", "Goods for sale")   // мод → UI, только чтение
        .param("Balance", "int", "Coins of the player")
        .function("Buy", f -> f.input("product", "struct:Product"))      // UI → мод: вызывается нодой графа
        .event("BalanceChanged", In)                                  // мод → UI: граф подписывается
        .defaults(MyMod.class, "uipacks/sdm_shop");                   // разметка по умолчанию
UiMods.register(shop);

// Открытие
UiScreenHandle screen = UiMods.open("sdm_shop:shop", Args.of("Products", products, "Balance", 100));
screen.implement("Buy", args -> Network.send(new BuyPacket(args.struct("product").get("id"))));
screen.set("Balance", 90);   // после ответа сервера
screen.send("BalanceChanged");
```

## Этапы

### 1. Контракт мода в Java — `core` — **сделан**

- `UiContract` (строитель): структуры, `param`, `var`, `event` In/Out, `native_` (функция, которую реализует Java),
  `overridable` (функция с реализацией в Java, которую граф может заменить своей и вызвать исходную как «Parent»).
- `UiMods.register` / `UiMods.contract(id)`; контракт не зависит от того, есть ли пак.
- `UiMods.open(id, args)` → `UiScreenHandle`: `set`, `get`, `send`, `on`, `implement`, `close`. Значения структур из
  Java: `Map`, `record` или `StructValue`; списки — `List`.
- Загрузчик экрана подмешивает контракт мода в контракт корня: член, которого нет в файле, создаётся с описанием из
  Java; член с другим типом — ошибка загрузки с понятным текстом.
- Нода графа `Native.Call` для `native_`/`overridable`; без реализации в Java — предупреждение в журнале, а не падение.
- Тесты: регистрация, открытие с данными, вызов `Buy` из графа доходит до Java, `overridable` с заменой и Parent.

Как сделано:

- `component.UiContract` — неизменяемый контракт со строителем: `struct`, `param`, `var`, `event`, `function`
  (`input`, `output`, `pure`, `overridable`, `description`, `body`). Типы пишутся текстом, как в документе.
- `pack.UiMods`: `register` (вместе со структурами, снимается `AutoCloseable`), `contract`, `contracts`,
  `load/screen/open(id, args)` → `pack.UiScreenHandle` (`set/get` параметров и переменных, `send`, `on`, `implement`,
  `call`, `openGui`, `close`).
- `Contract`: `provided()`, `isProvided(name)`, `natives()`, `nativeFunction(name)`. Подмешивание в
  `ComponentDefinition.parse(id, document, contract)`; `UiPacks.load` подставляет контракт по идентификатору экрана сам.
- `LoadOptions.contract(...)` и `LoadOptions.arguments(...)`: значения применяются до `Construct`.
- `ComponentInstance`: `implement`, `call` (с заменой из документа), `callNative` (без неё), `variable(name[, value])`.
- Ноды `Native.Call` и `Native.Parent`; без реализации в Java — значения по умолчанию и одно предупреждение в журнал.
- Значение структуры из Java — `Map` или любой `record` с теми же полями.
- Отличие от замысла: `native_` и `overridable` — одна функция `function(...)` с признаком `overridable()`.
- Тест `UiModsTest` (8).

### 2. Закреплённые члены в редакторе — `editor` — **сделан**

- Панель Contract / My Blueprint: замок у членов из Java; Delete, Rename и смена типа недоступны, подсказка
  «Provided by sdm_shop». Значение по умолчанию, описание, категория правятся.
- Палитра графа: группа «sdm_shop» с нодами вызова Java-функций и событиями.
- Проверка проекта: член контракта пропал или сменил тип в файле → ошибка с кнопкой «Restore».
- Предпросмотр: Java-данных в редакторе нет, поэтому у контракта есть **образцы** (`.sample(...)` в строителе): товары
  для предпросмотра, чтобы экран не был пустым.

Как сделано:

- Экран проекта с пространством имён мода получает контракт мода: `Project.screenContract(path)` →
  `EditorSession.provided(contract)` → `Library.providing(...)`. По библиотеке корня контракт видят разбор, граф,
  палитра, предпросмотр, проверка (`DocumentValidator`, `Project.check`) — простое дерево проверяется обёрнутым.
- My Blueprint: члены мода с замком (`ContractRow.provider`), в том числе не объявленные в файле; Rename и Delete
  выключены. Ядро тоже отказывает: `Renames.provided`, `ContractEdits.remove`; смену типа отклоняет проверка контракта.
- Details: тип и мод — текстом; Default и Description правятся, первая правка объявляет член в файле одним шагом отмены.
- Группа `<NS> FUNCTIONS`: Override создаёт функцию той же формы с `Native.Parent` внутри (`FunctionEdits.override`),
  Open Override / Remove Override. В каталоге нод `Native.Call`/`Native.Parent` получили выбор имени.
- Образцы `UiContract.Builder.sample(...)`: предпросмотр и Play показывают их (`ComponentHost.samples`), в игре не
  используются.
- Отличие от замысла: кнопки «Restore» в проверке нет — член, которого нет в файле, подмешивается сам, а смена типа
  отклоняется сразу.
- Тесты: `ModContractEditorTest` (6), снимок `EditorSnapshotsTest.modScreen` (`mod-screen`, `mod-contract`,
  `mod-function`). В игре не проверялось: зарегистрированного контракта в игре пока нет (появится в примере этапа 6).

### 3. UI по умолчанию и пак поверх — `core` + `editor` — **сделан**

- Поиск экрана по слоям: паки игрока (`config/unigui/packs/`) → паки модов; файл берётся из первого слоя, где он есть.
  Текстуры и виджеты — так же.
- Библиотека: «Customize UI of sdm_shop» создаёт проект с тем же пространством имён и копирует в него файлы мода
  (все или выбранные). Экспорт кладёт в пак только файлы, которые отличаются от мода.
- Content Browser отмечает файлы: «из мода, не изменён» / «изменён» / «свой». Меню файла: «Reset to Default».
- Версия контракта: мод обновился и контракт поменялся → проверка проекта показывает, что поправить.

Как сделано:

- `UiPacks.pack(ns)` — сложение слоёв по файлам (`AssetPack.layered`), `UiPacks.layers(ns)` — слои снизу вверх.
  Документ верхнего слоя закрывает документ нижнего с другим расширением. Шейдеры читаются через слои; снятие
  верхнего пака снова ставит виджеты и структуры нижнего (`PackInstallation.reinstate`).
- `Project.defaults()` — пак мода под проектом (явный или из `UiPacks.modPacks()` по пространству имён);
  `Project.origin(path)` — `OWN` / `DEFAULT` / `MODIFIED`; `resetToDefault(paths)` — одна отменяемая правка;
  `toOverlayArchive()` — только свои и изменённые файлы, им пользуется `PackLibrary.export`.
- `PackLibrary.customize(modPack)`; в списке проектов — «Customize UI of <ns>».
- Content Browser: плашки `MOD` / `EDITED` (`ContentTile.mark`), пункт «Reset to Default».
- Версия контракта отдельно не хранится: проверка проекта уже сверяет экран с текущим контрактом мода (этап 2).
- Выбор отдельных файлов при «Customize» не сделан: копируются все, неизменённые в экспорт не попадают.
- Тесты: `PackLayersTest` (3), `ContentModDefaultsTest` (2), снимок `EditorSnapshotsTest.modDefaults`. В игре не
  проверялось: ни один мод пока не кладёт папку `uipacks/`.

### 4. Редактор как инструмент — `common`, `demo` — **сделан**

- Экран библиотеки вместо демо: проекты, UI модов, паки; создать, открыть, импортировать, удалить.
- Вход: команда `/unigui editor` (библиотека: выбор или создание проекта) и `/unigui editor <project>` (сразу проект);
  подсказка имён проектов при наборе.
- Демо (магазин, окно, шейдер) — пример-проект в библиотеке, а не точка входа.
- Открытие из мира: игра на паузе в одиночной игре, предпросмотр Minecraft-виджетов работает.

Как сделано:

- `ProjectBrowser` (editor): проекты (Open, Remove с вопросом → `trash/`), UI модов (Customize), паки без проекта
  (Import), примеры (Add), New Project. `EditorApp` держит одно окно: библиотека ↔ редактор проекта, File → Projects.
- `PackLibrary.addProject`, `PackLibrary.removeProject` (перенос в `trash/<имя>-<время>`).
- `/unigui editor` и `/unigui editor <project>` с подсказкой имён (`TestCommands`); захват `editor:<project>`.
- Демо: `UiEditorScreen.EXAMPLE` — пример в библиотеке; `open()` — библиотека, `open(name)` — проект. Старая
  «починка» демо-проекта (дописывать недостающие файлы примера) убрана: пример — обычный проект.
- Пауза в одиночной игре уже была (`UniScreen.pauseGame` по умолчанию), предпросмотр Minecraft-виджетов работает.
- Команда регистрируется там же, где остальные `/unigui` (миксин `Commands`), то есть в одиночной игре; на выделенном
  сервере её нет — для клиентской команды нужен отдельный хук загрузчика.
- Тесты: `ProjectBrowserTest` (4), снимок `EditorSnapshotsTest.library`. В игре (26.3 Fabric): библиотека открылась,
  Open открыл сохранённый проект `demo`, папка проектов не изменилась.

### 5. Настройки редактора сохраняются — `editor` — **сделан**

- `config/unigui/settings.xaml`, ключи `editor.*`: раскладка панелей по режимам, размер плиток Content Browser,
  раскрытые папки, последняя открытая папка, открытые вкладки проекта, масштаб полотен.
- Пишется при изменении с задержкой и при закрытии; битый файл не мешает запуску.
- Цвета папок остаются в проекте (`.folder-colors`): они относятся к проекту, а не к игроку.

Как сделано:

- `EditorSettings` (editor): один объект на файл, сборщики по окну (`onCollect`/`onRelease`/`release`), `touch()`
  собирает в потоке интерфейса, запись в фоне через секунду, `flush()` при закрытии, хук выхода из JVM.
- `EditorState.attach` в `UiEditor.project(..., library, ...)`: раскладки (`EditorShell.arrangements()` /
  `arrangement(name, snapshot)`), вкладки (`ContentBrowser.openFirst` открывает прошлые), вид документов
  (`DocumentModes.viewOf` читает из настроек; `GraphPanel` отдаёт камеру по `EditorState.Collecting`).
- `ContentBrowser.remember`: размер плиток, раскрытые и показанная папки. Viewport: выбор окна, GUI Scale, масштаб.
- `EditorApp` пишет настройки при переходе к библиотеке, другому проекту и Close.
- Тесты: `EditorSettingsTest` (4); снимки демо начинают с чистых настроек. В игре (26.3 Fabric): режим Graph и папка
  Widgets вернулись после перезапуска.

### 6. Пример и документация — **сделан**

- Пример-мод в `demo`: магазин с контрактом `demo:shop`, Java-обработчиком покупки и паком по умолчанию.
- Страница вики: как мод объявляет контракт, кладёт UI по умолчанию и открывает экран; как игрок настраивает UI.

Как сделано:

- Пространство имён `demo` уже занято проектом-примером редактора, поэтому магазин — `demo_shop:shop`.
- `demo/.../mod/DemoShopMod`: контракт (структура `DemoShopProduct`, параметры `Title`/`Products`/`Balance`,
  переменная `Message`, событие `BalanceChanged`, закрытая `Buy` с Java-телом, заменяемая `PriceText`, образцы),
  `register()`, `open()`. Регистрация — вместе с командами (`TestCommands.register`) и при открытии редактора.
- Пак по умолчанию `demo/src/main/resources/uipacks/demo_shop/`: `screens/shop.xaml` (граф строит строки товаров,
  цену даёт `PriceText`, покупку — `Buy`) и `components/productRow.xaml`.
- Команда `/unigui shop`, режим захвата `demo_shop`.
- Попутные исправления: один и тот же пак мода, найденный дважды (jar и вложенный jar), ставится один раз;
  `EditorSession.provided` перепроверяет документ (иначе статус-бар показывал ошибки на экране-`Component` мода);
  `ContentBrowser.openFirst` открывает сначала экран; `EditorState.reopen` читает активную вкладку до открытия
  вкладок (открытие перезаписывало её).
- Вики: аннотации на `UiMods`, ключи `ui.mods.*` в `docs/lang/en.json` и `ru.json`, страница
  `api/mod-screens/ui-mods.md`.
- Тесты: `DemoShopModTest` (3). В игре (26.3 Fabric): `/unigui shop` открывает окно, Buy снимает монеты и выключает
  дорогие товары; Customize UI of demo_shop открывает экран мода с замками и «No problems».

## Решения автора (2026-12-13)

1. **Слои паков — по файлам.** В паке игрока лежат только изменённые файлы; остальные берутся из мода.
2. **Функции из Java — оба вида**: `native_` (граф только вызывает) и `overridable` (граф может заменить реализацию
   и вызвать исходную как Parent).
3. **Вход в редактор — команда.** `/unigui editor` открывает выбор проекта или создание нового;
   `/unigui editor <project>` сразу открывает проект. Клавиши и кнопки в настройках мода не будет.

## Проверка на каждом этапе

Тесты `core`, `editor-kit`, `editor`, `demo`, сборки всех версий, GTNH и Cleanroom; снимки экранов; проверка в игре
26.3 с возвратом папки проектов к исходному виду.
