# XAML, components, graphs and the editor

This page describes the data formats the in-game editor works on and the Java API behind it. Everything here is data:
documents are XAML, graphs are stored inside component documents and run by an interpreter, projects are folders that
pack into one archive.

## Documents

| Kind | Root | Folder in a project | Purpose |
|------|------|---------------------|---------|
| Screen | any widget (`<VBox>`…) | `screens/` | a UI screen |
| Component | `<Component x:Name="Tag">` | `components/` | reusable widget with a contract and behaviour |
| Struct | `<Struct x:Name="Name">` | `structs/` | typed record passed between graphs, params and events |
| Resource | any file | `textures/`, `fonts/`, `shaders/` | assets |

A project also has `pack.xaml`, the manifest (`id`, `version`, `name`, `description`).

## Components

```xml
<Component x:Name="ProductCard" xmlns:x="https://unigui.dev/xaml">
  <Component.Contract>
    <Param Name="Title" Type="string" Default="Iron Sword"/>
    <Var   Name="Seen"  Type="int"/>
    <Event Name="Buy"     Direction="Out" Args="title:string"/>
    <Event Name="Refresh" Direction="In"/>
  </Component.Contract>
  <VBox id="card">
    <Label text="{Param Title}"/>
    <Button text="Buy" onClick="{Raise Buy}"/>
  </VBox>
  <Component.Graph>
    <Node Id="refresh" Type="Event.Refresh" X="0"   Y="0"/>
    <Node Id="reset"   Type="Param.Set" Name="Title" value="Refreshed" X="220" Y="0"/>
    <Wire From="refresh.then" To="reset.exec"/>
  </Component.Graph>
</Component>
```

* **Param** is set from outside and read in the body with `{Param Name}`; types: `string`, `int`, `float`, `double`,
  `long`, `bool`, `color`, `texture`, `object`, `struct:Name`, `component:Name` (a reference to an authored widget), `widget`, `widget:Label` (a reference to a built-in widget), and the
  collections `list:T`, `set:T` and `map:K:V` (for example `map:string:struct:Item`; a key is a string, a number or a bool).
  In the editor the type is picked from a searchable tree, a second button picks Single, List, Set or Map, and a struct or a
  widget can be dragged from the Content Browser onto a type, the struct's fields, a variable group or the graph.
* **Var** is private state of the graph. The body can show it with `{Var Name}`; the property follows `Var.Set`.
* **Event**: `Direction="In"` is called from outside, `Direction="Out"` is sent to the parent. In the graph every event
  has both forms: `Event.Name` (shown as `On Name`) handles it, `Raise.Name` fires it. `On` of an outgoing event runs when
  the component raises it, so `{Raise Buy}` on a button can be handled in the same graph. `Raise` of an incoming event
  queues it for the component itself. `{Raise Name}` in the body works for outgoing events only.
  `Args="name:type, …"` declares arguments; `Coalesce="true"` merges incoming events within a frame.
* **Custom events** are declared by an `Event.Custom` node and stay inside the graph (`On Name`, `Raise Name`).
* The Contract panel lists entries in groups like My Blueprint: click selects an entry and shows its details in the
  inspector, right click renames or deletes it. Dragging an entry onto the graph offers Get/Set or On/Raise; dragging it
  onto an inspector row binds the property, and an outgoing event dropped on an action becomes `{Raise Name}`.
* In the editor a right click on an inspector row promotes the property to a variable or a parameter (`Promotions`): the
  current value becomes the default and the property is bound to the new entry. Numbers, booleans, colors and textures
  keep their type; enums, sizes and insets become `string` entries written like the attribute (`auto`, `50%`, `Row`,
  `4 8`), parsed by the property itself, so a wrong value fails the graph run. The Run panel holds preview values,
  Send buttons; they work against the instance started by Play; the design preview never receives them.
* Java creates instances with `Xaml.component(id).create(Args)`, sets params with `instance.set(...)`, listens with
  `instance.onEvent(...)` and sends events with `instance.send(...)`.

### Graph node types

| Group | Types |
|-------|-------|
| Entry | `Event.Construct`, `Event.Destruct`, `Event.<Event>` |
| Flow | `Flow.Branch`, `Flow.Sequence` (`Count`), `Flow.ForEach`, `Flow.ForEachSet`, `Flow.ForEachMap`, `Flow.Repeat`, `Flow.While`, `Flow.Delay`, `Flow.CancelDelay` (`Target`), `Flow.Reroute` |
| Values | `Math.Add/Subtract/Multiply/Divide`, `Math.Min/Max/Modulo/Round`, `Math.Compare` (`Op`), `Logic.And/Or/Not/Select`, `Text.Concat/Contains/ToNumber`, `Value.Literal` (`ValueType`, `Value`), `Value.Reroute` |
| Sets | `Set.Make` (`Of`, `Count`), `Set.Add/Remove/Contains/Length/ToList/Union/Intersection/Difference`, `List.ToSet` |
| Maps | `Map.Make` (`KeyType`, `Of`, `Count`), `Map.Find/Add/Remove/Contains/Length/Keys/Values` |
| Lists | `List.Make` (`Of`, `Count`), `List.Get/Set/Add/Remove/RemoveAt/Length/Contains/IndexOf`, `Var.AddItem/RemoveItem/Clear` (`Name`) |
| Functions | `Function.Call` (`Name`); inside a function `Function.Entry`, `Function.Return` |
| State | `Param.Get/Set` (`Name`), `Var.Get/Set` (`Name`) |
| Output | `Raise.<Event>`, `Call.<function>` (registered with `GraphFunctions.register`) |
| Debug | `Debug.Print` (`value`, any type): a line in the Output Log while playing in the editor, in the game log otherwise (`LoadOptions.print` redirects it) |
| Widgets | `Widget.Reference` (`Target`) gives a reference; `Widget.Get`, `Widget.Set` (`Property`), `Widget.AddChild`, `Widget.Clear` take it on the `target` pin. The older form with a `Target` attribute instead of the wire still works |
| Components | `Component.Create`, `Component.Get/Set` (`Name`), `Component.Send` (`Event`), `Dispatcher.Bind/Unbind`, `Event.Custom`, `Event.Call` |
| Animations | `Animation.Play` (`speed`, `loops`; 0 loops = until stopped), `Animation.Reverse`, `Animation.Stop`, `Animation.IsPlaying`, entry `Animation.Finished` (`Name`) |
| Structs | `Struct.Make`, `Struct.Break`, `Struct.With` (`Struct`, `Field`) |

Attributes named like an input pin are that pin's default value (`value="Refreshed"`). `GraphCompiler.compile` checks a
graph strictly; `GraphCompiler.check` is the lenient mode the editor uses while a graph is half built.
`<Comment Id Text X Y Width Height/>` is a frame around nodes and does not affect the graph.

`Dispatcher.Bind` gets an extra input for every argument of the handler that the event does not carry. The value is
captured when the node runs, so cards created in a loop remember their own list item.

A loop that does not end stops the run with an error: `Flow.While` after 10 000 rounds, a whole run after 200 000 steps.

### Functions

```xml
<Component.Functions>
  <Function Name="PriceText" Inputs="price:int" Outputs="text:string" Pure="true">
    <Var Name="Total" Type="int"/>
    <Node Id="entry" Type="Function.Entry"/>
    <Node Id="line" Type="Text.Concat" b=" coins"/>
    <Node Id="result" Type="Function.Return"/>
    <Wire From="entry.then" To="result.exec"/>
    <Wire From="entry.price" To="line.a"/>
    <Wire From="line.result" To="result.text"/>
  </Function>
</Component.Functions>
```

* `<Var>` inside a function is a local variable: it starts over on every call.
* A `Pure` function only computes a value: its call has no flow pins. A pure function without inputs and with one output
  can be bound to a property, `text="{Function Name}"`; it is computed again every frame.
* A function runs at once, so events, delays and `Dispatcher.Bind` belong to the event graph.

### Animations

```xml
<Component.Animations>
  <Animation Name="Appear">
    <Track Target="window" Property="opacity">
      <Key Time="0" Value="0"/>
      <Key Time="0.25" Value="1" Easing="cubic-out"/>
    </Track>
  </Animation>
</Component.Animations>
```

* `Target` is the `id` of a widget in the body, `Property` any of its attributes except actions, ids and style classes.
  Values are written like the attribute. Numbers, colors, insets and sizes of one unit change smoothly, the rest switches
  at the key.
* `Easing` belongs to the key being approached: `linear` (default), `step`, `quad-in/out/in-out`, `cubic-…`, `expo-…`,
  `back-in/out` or `cubic-bezier(x1, y1, x2, y2)`. The animation lasts until its last key.
* `Reverse` plays towards the start from the current place; `Play` on an animation that is going back turns it around.
  Buttons raise `onHovered` and `onUnhovered`, so a hover response is Play and Reverse of one animation.
* `transformOrigin="center"` makes `scale` and `rotation` work from the middle of a widget.
* Java: `instance.animations().play("Appear")`, `reverse`, `stop`, `onFinished(name, listener)`.
* The design preview never plays animations by itself (`ComponentPreview.still()`); `WidgetAnimations.hold` shows a moment.

## Graph nodes from classes

A graph node is a class. Its pins are fields, its settings are attributes, and one call registers it for every editor
listed in `providers`:

```java
@GraphNode(id = "MyMod.MachineInfo", title = "Machine info", category = "Machines")
public final class MachineInfoNode extends PureNode {     // FlowNode for a node with an exec input
    @InputPort public Object machine;
    @OutputPort public String status;
    @OutputPort(type = "list:string") public List<String> recipes;

    @Override
    protected void compute() {
        status = ...;
    }
}

NodeRegistry.register(MachineInfoNode.class);            // at mod start; the order is the palette order
```

- Pin types come from the field (`double` → `float`, `int`, `boolean` → `bool`, `String`, `List`, `Set`, `Map`,
  `Object` → `any`) or from `type`. A capital letter is a type variable: `@InputPort(type = "list:T")` and
  `@OutputPort(type = "T")` give the output the element type of the wired list.
- `@InputPort(required = true)` stops the node until the pin is wired; `initial` is the value a node gets when it is
  added from the palette.
- `@NodeAttribute` fields (`int` with `min`/`max`, `String` with `options`, `boolean`, `ParamType`) are read before
  `ports(NodePorts)`, which adds pins that depend on them (`Flow.Sequence` makes `then0..thenN`).
- A `FlowNode` gets the `exec` input; its outputs are `Exec` fields: `then.fire()` continues, `body.runThenReturn(state)`
  runs a branch and comes back (`resumed()` returns the state), which is how loops are written.
- `sign` draws a short sign instead of the header (`+`, `AND`), `color` sets the header color.
- `providers` lists the editors that offer the node. `BlueprintNodes` is the component graph; a provider can reject
  nodes it cannot run (`NodeProvider.reject`), so the shader graph will accept only nodes that write GLSL.

Nodes that depend on the document read it in `ports()` through `scope()` (`NodeScope`): the contract, the function
the graph belongs to, the types of wired pins, the custom events and the other nodes of the graph. What they find
they keep in fields, which every run of the node receives. `NodePorts` can change a pin type (`type`), move a pin
(`toEnd`), make the node an entry point of an event (`entry`) or a pure function without `exec` (`pure`).
`scope().fail(message)` reports an error with the author's own text.

- An id like `Raise.*` describes a family: `Raise.Buy`, `Raise.Close`…; `scope().suffix()` is the part after the dot.
- `palette(NodePalette)` decides what the palette offers: by default the node itself, a document node one entry per
  parameter, event or animation (`Param.Get` also adds the matching `Param.Set`).
- `@GraphNode(eventGraphOnly = true)` keeps a node out of functions (`Flow.Delay`, event handlers),
  `palette = false` hides service nodes (reroutes, `Function.Entry`).
- `runtime().instance()` is the running component: its parameters, events and animations.

Every node of the component graph is declared this way: `xaml/logic/node/builtin` (flow, math, logic, text,
collections) and `xaml/logic/DocumentNodes` (events, parameters, variables, functions, animations, delays, widgets,
structs, created components). The compiler knows no node type itself.

## Lists and templates

```xml
<VirtualListView items="{Binding catalog}" itemHeight="48">
  <VirtualListView.ItemTemplate>
    <ProductCard Title="{Item title}" key="{Item id}"/>
  </VirtualListView.ItemTemplate>
</VirtualListView>
```

`{Item}` is the record, `{Item field}` a field, `{Item product.title}` a field of a nested struct.

## Styles

```xml
<VBox.Resources>
  <Style x:Key="Primary" TargetType="Button">
    <Setter Property="text" Value="Go"/>
  </Style>
</VBox.Resources>
<Button Style="{StaticResource Primary}"/>
```

`BasedOn` chains styles. The validator checks every setter against the target type.

## Anchors

Anchors place a widget relative to its parent without flow layout.

* Child of a `StackPanel` or a cell of a `GridBox`: `horizontalAlignment` / `verticalAlignment` (`start`, `center`, `end`, `stretch`) plus
  `margin` as the offset.
* `position="absolute"` in any parent: `left`, `right`, `top`, `bottom` insets (`left` and `right` together stretch).
  Centering needs a stack slot.

`Anchoring.anchor` and `Anchoring.move` are the editing API; moving only changes offsets, so the anchor stays.
A slot margin is never negative: the widget stops at the edge of its slot. `Resizing` changes the size by a dragged side
and keeps the opposite side in place.

## Projects and packs

`Project` is the editor-side model of a folder with the layout above.

```java
Project project = Project.open(folder);          // or Project.create(manifest) / Project.of(pack)
EditorSession screen = project.session("screens/main.xaml");   // one shared history per document
project.createComponent("Card");
project.rename("components/card.xaml", "ProductCard");         // updates tags in every document
project.deleteIfUnused("structs/product.xaml");                // refuses while something refers to it
project.check();                                               // validates the whole project
project.install();                                             // components and structs available at runtime
project.save(folder);                                          // or project.toArchive() for a pack
project.refreshFrom(folder);                                   // pick up external edits; unsaved work is kept
project.undo();                                                // undo create/delete/rename/resource/manifest steps
```

Structural steps (create, delete, rename of files, struct and field renames, resources, manifest) have their own undo
history of up to `Project.HISTORY_LIMIT` steps; `undo()` restores the whole project as it was before the step and
closes the sessions of changed files. Edits inside a document stay in that document's own history.

`ProjectAutosave` keeps a backup of unsaved work next to the project folder, in `<folder>.autosave.zip`. It never touches
the project's own files. `UiEditor.project(...)` uses it whenever the project has a save folder; another host can drive it
itself:

```java
ProjectAutosave autosave = new ProjectAutosave(project, folder); // right after the project is opened
autosave.recovery();          // the backup of an interrupted session: its time and the changed files
autosave.restore();           // or autosave.discard(); until one is called, no new backup is written
autosave.tick(deltaSeconds);  // every frame; writes in the background after a pause in editing
autosave.flush();             // when the editor closes
```

The backup is removed once everything is saved. `Project.save` writes each file through a temporary one, so a crash in the
middle leaves the previous version.

`AssetPack.read(bytes)` opens an archive with size limits and path checks, `pack.install()` registers its structs and
components, `pack.screen(name, options, decoder)` loads a screen with the pack's textures.

## Namespaces and opening screens

The pack id is its namespace, like a Minecraft datapack: lowercase letters, digits and `_ . -`. Several packs of one UI
live side by side and refer to each other by namespace:

- the screen `screens/menus/main.xaml` of the pack `shop` is `shop:menus/main`;
- inside a pack, `icons/sword.png` is its own `textures/icons/sword.png`; `ui_common:icons/coin.png` is a file of the
  pack `ui_common`; a namespace without an installed pack is a game asset (`minecraft:textures/...`);
- a component in `components/cards/badge.xaml` is registered as `shop/cards/badge` (its tag is still its `x:Name`).

```java
UiPacks.open("shop:menus/main");                       // load, wrap in a UniScreen and open
UniScreen screen = UiPacks.screen("shop:main", options); // the same without opening; closing it closes the bindings
LoadedScreen<Widget> loaded = UiPacks.load("shop:main"); // only the widget tree
UiPacks.screens();                                     // every screen of every installed pack
```

### Packs inside a mod

A mod ships its packs in an `uipacks/` folder next to `assets/`, either unpacked or as archives:

```
src/main/resources/
    assets/mymod/...
    uipacks/
        shop/                  unpacked: pack.xaml, screens/, components/, textures/ ...
            pack.xaml          <Pack Id="shop" Version="1.0" Name="Shop"/>
            screens/main.xaml
        hud.zip                or an archive exported by the editor
```

At start every backend finds the `uipacks/` folders of all mods (Fabric, Forge, NeoForge, 1.7.10, 1.12.2) and
installs the packs; nothing has to be registered in code. Then `UiPacks.open("shop:main")` opens the screen. A pack
with the same namespace in `config/unigui/packs/` is installed on top and replaces the mod's one, like a resource
pack. Packs that fail to open are written to the log with the mod and path. `ModPacks.scan(roots, problems)` reads
the folders directly, `UiPacks.modPacks()` lists what was found.

Every installed pack is listed in `UiPacks`, whoever installed it. If two packs have the same namespace, the last
one wins until it is removed. The backends call `UiPacks.useDefaultLibrary()` at start: packs from
`config/unigui/packs/` are installed, and before a screen loads the folder is checked (at most once a second, file
sizes and times only), so a new export from the editor is picked up without restarting the game.

## BAML and saving live widgets

BAML is the binary form of a XAML document: the same markup tree, every name and value stored once in a table. It is
shorter than the text (about 3 times on a list of similar widgets) and is read without parsing, which suits sending UI over the network. Reading checks
every count and index, so data from the network cannot crash the client or allocate huge arrays.

```java
byte[] binary = Baml.compile(xamlText);       // or Baml.write(document)
String text = Baml.decompile(binary);         // back to XAML
Widget root = Xaml.load(binary);              // loading accepts BAML and UTF-8 XAML
String xaml = Xaml.save(widget);              // a live widget tree back to XAML
byte[] baml = Xaml.saveBaml(widget);          // or to BAML
Xaml.snapshot(widget).diagnostics();          // what could not be saved (event handlers set from code, etc.)
byte[] pack = AssetPack.read(zip).toBinary(); // the same pack with every document as BAML
```

Packs may hold `.baml` documents next to or instead of `.xaml`; installation and screens read both. Opening a binary
pack in the editor turns its documents back into XAML.

## Folders and projects in the editor

The Content Browser creates nested folders (`New -> Folder`, or `New folder` in a folder's menu), creates documents in
the folder that is shown, renames and deletes folders with everything inside (one undo step), and moves files and
folders by dragging them onto a folder. A screen stays in `screens/`, a widget in `components/`; a texture that a
document uses does not move, because the link would break. Empty folders are saved to disk and into the pack.

`File -> Pack Settings` (or the info button of the Content Browser) edits the namespace, name, version and
description. After a namespace change the project stays in its folder, the pack is exported as
`packs/<new namespace>.zip`, and the old export of this project is removed so the game does not load both.

An editor built with `UiEditor.project(project, folder, library, options, theme, customize, opener)` also has
`File -> New Project` and `File -> Open Project`: the projects of `config/unigui/projects/` and the packs of
`config/unigui/packs/` that have no project yet (importing makes a project of them). The current project is saved
before the switch; the opener rebuilds the editor for the other project.

## Config folder and the pack library

The library keeps everything it needs in one folder inside the game config directory (the backend passes the path):

```
config/unigui/
    settings.xaml     UI settings (UiSettings)
    packs/            ready Asset Pack files (*.zip): the editor exports here, the game reads from here
    projects/         editor projects as folders
```

```java
PackLibrary library = PackLibrary.open(configDir.resolve("unigui"))
        .bundled(MyMod.class.getClassLoader(), "assets/mymod/unigui/default.zip");   // default assets shipped in the mod jar
PackLibrary.Live live = new PackLibrary.Live(library);   // installs every pack
// every second or two, from the game tick:
live.poll();                                              // reinstalls only if files in packs/ changed
UiSettings settings = library.settings();
float scale = settings.getFloat("scale", 1.0f);
```

* Packs are installed in this order: packs bundled in the mod first, then packs from `packs/`. For one pack id the higher
  version wins; at equal versions the player's file replaces the bundled one. Replacements and broken files are listed in
  `Installed.problems()` and never stop the other packs.
* `library.export(project)` writes `packs/<id>.zip` through a temporary file, so a running game never reads a half
  written pack. `UiEditor.project(project, library)` does this for its Export button and saves the project folder
  under `projects/<id>`.
* `settings.xaml` stores only what the player changed; missing keys give the default passed in the getter, and a corrupt
  file means defaults plus `UiSettings.problem()`.
* `Project.poll(folder)` is the same cheap check for an editor project folder edited by an outside tool.

## Edit API

All edits go through `EditorSession.apply(edit)` and land in one undo history.

| Area | Class |
|------|-------|
| widget properties, children | `Edits` |
| several edits as one undo step | `EditorSession.transaction(label, body)` |
| a drag: many edits, one undo step | `EditorSession.apply(edit, gesture)` with the same `gesture` object |
| several selected widgets | `EditorSession.selectAll`, `toggleSelection`, `selection()`; `selected()` is the last one |
| widgets as clipboard markup | `WidgetFragments` |
| size by a side or a corner | `Resizing` |
| contract (params, vars, events) | `ContractEdits` |
| graph (nodes, wires, values, comments) | `GraphEdits` (every edit takes a function name or `GraphSource.EVENTS`), node catalog `NodeCatalog` |
| functions and local variables | `FunctionEdits` |
| copy, paste, collapse to function | `GraphFragments` |
| rename with references | `Renames` (params, vars, events, functions and their pins), `GraphEdits.renameNode`, `Project.rename` |
| structs | `StructEdits` |
| styles | `StyleEdits` |
| list templates | `TemplateEdits` |
| anchors | `Anchoring` |
| typed value input | `ValueEditing` (color, number, toggle, choice, insets, size, resource); `editorForType` for contract defaults and graph pins |

A rejected edit never changes the document; the reason is in `session.diagnostics(EditorSession.Channel.EDIT)`.

## Preview and debugging

* `Preview` shows a screen, `ComponentPreview` shows a component with sample param values and an event log. Both keep
  the last good tree while the document has errors. `ComponentPreview.onLog` reports events, `Debug.Print` lines and graph
  errors as they happen.
* `ComponentPreview.trace()` records every graph run (`GraphTrace`): nodes in order, their outputs, the flow they took
  and the node that failed. The editor steps through the last run.
* `ComponentPreview.debugger()` (`GraphDebugger`) sets breakpoints on flow nodes. A run stops **before** the node, the
  handler returns and the UI keeps running; `resume()` continues to the next breakpoint, `step()` runs one node and stops
  before the next. While a run is stopped the graph's delays are frozen and new events wait in a queue. Pure nodes cannot
  be stopped (they run inside the step of the node that needs them) and nested runs started by custom events do not
  check breakpoints. Breakpoints belong to the editor, so they survive preview rebuilds and disappear with their node.
  In the Graph panel: Breakpoint button or F9 on the selected nodes, Continue, Step node.

## Editor module

`dev.sixik.unigui.editor` is a separate Gradle module.

* `DocumentEditor` — the shared `EditorShell` from `editor-kit` (docking, menus, toolbar, status bar, layouts, shortcuts)
  plus an `EditorContext` with the current document, selection and commands; panels implement `EditorPanel`.
  `context.documents()` lists the open documents; each keeps its own selection and view state.
* `UiEditor.shell(document)` — editor of one file; `UiEditor.project(project, saveFolder, exportFile)` — editor of a
  project with a Content Browser and a tab per open document.
* A document is shown in a mode: Designer, Graph, Styles or XAML; a struct has Fields and XAML. A mode only changes the
  visible panels. Other panels open from the Window menu; View → Reset Layout restores the mode.
* Any screen can have variables, events and a graph. The first one wraps the root widget in `<Component>` in the same undo
  step (`WidgetRoot.ensure`), and the file still opens as a screen. The Events group of the
  Inspector links an action such as `onClick` to a graph event and leads to its node.
* A widget with an `id` (Is Variable in the Inspector) is visible to the graph: it is listed in the Contract panel and can
  be dragged onto the graph. `Renames.widget` renames it with its nodes; `WidgetVariables.usages` finds the nodes that use it.
* Value changes are actions too: `onValueChanged` (Slider), `onTextChanged` (single-line inputs), `onCheckedChanged`
  (Checkbox, ToggleButton, ToggleSwitch), `onSelectionChanged` (ComboBox). Raised as a component event they carry the new
  value (`Meta.payload`); they do not fire while a document loads.
* `Project.schema()` knows the project's own components, including unsaved edits, without registering them in the running
  game. `Project.save(folder, path)` writes one document; `Project.save(folder)` also removes renamed and deleted files.
* Look: `editor.style.EditorStyles` is the Unity dark theme (palette, row height 18, inputs, buttons, combo boxes,
  checkboxes, tree, context menus, scrollbars); `UiEditorTheme` uses it for the shell, and `EditorStyles.apply(root)`
  restyles a panel subtree after every rebuild, so the look lives in one place.
* Panels: Content Browser (a folder tree of the project and of the game's textures, shaders, entities and items; a grid
  of previews whose size slider turns it into a list; search, create and rename in place; drag a widget into the design
  or an asset onto a property, the Background group, a variable or its group), Hierarchy (a `TreeView` like the Unity scene hierarchy: expandable rows, drag and drop, right-click
  menu, scrolls to the selection), Palette (grouped list of widget types, click or drag), Inspector (groups, typed
  editors, anchor picker), Viewport (the interface fills the panel; Play runs an independent copy built from the current
  document, so clicks and graphs in the copy never touch the edited document or its preview), XAML, Problems,
  Contract, Graph (event graph and functions, breakpoints), Struct, Styles.
* Several widgets: `Ctrl`+click in the Hierarchy or the Viewport adds one, `Shift`+click in the Hierarchy takes a range, a
  frame drawn from the empty space takes what is inside. They are moved, deleted, duplicated and dragged together, each as one undo step;
  the Inspector shows their common properties. `Ctrl+C`/`X`/`V` works between documents, and the clipboard holds plain XAML.
* Wrap With in the widget menu puts the selected siblings into a container; the container takes over their anchor, margin or
  grid cell. Extract to Widget moves a widget with its content into a new component of the project and leaves its tag in
  place: bindings become parameters, `{Raise}` becomes events, styles of the parents are copied. A widget whose inner
  names are used by the graph or an animation is refused with the list of places. In code these are
  `WidgetWrapping.wrap(session, nodes, "VBox")` and `WidgetExtraction.of(session, node)` + `extract(project, "Name")`.
* Handles around the selected widget resize it, `Shift` keeps the proportions of a corner drag.
* The preview takes a game window size in monitor pixels and a Minecraft GUI Scale (`Auto` or a number; a scale the game
  would not allow is reduced). `GameWindow` in `xaml.preview` computes the room exactly like the game, including the own
  scale of a `<Screen>`. A widget that ends up outside the screen or
  smaller than its own size is named above the preview.
* A dragged or resized widget snaps to the sides and centers of its neighbours and parent, and a line shows what it is
  aligned with. `Ctrl` during the drag or the magnet button above the preview turns it off (`Snapping` in `xaml.edit`).
* XAML text: `Ctrl+F` finds, `Ctrl+H` replaces; match case, whole word and regular expressions (`$1` in the replacement).
  It is part of `CodeEditor`, so any screen with this widget has it.
* Folding: arrows next to line numbers, `...` after a folded line; `Ctrl+Shift+[` / `Ctrl+Shift+]` at the caret,
  `Ctrl+Alt+[` / `Ctrl+Alt+]` for all blocks. XAML folds by tags, JSON by brackets, other text by indentation.
* `Ctrl+G`: go to line (`12`, `12:5`, `+3`). The word under the caret is highlighted everywhere in the text;
  search matches, occurrences, problems and the caret line are marked on the scrollbar.
* Find in Project (`Ctrl+Shift+F`): widgets, variables, functions, graph nodes, comments, animations and other text in
  every file, unsaved edits included (`ProjectSearch` in `xaml.project`). A click opens the file in the matching mode and
  shows the place; the list stays open.
* Output Log: events, `Debug.Print`, graph errors and Play start/stop from every run, with the time and the document.
  Search, filters by kind, Copy All in the right-click menu. The text is selected and copied like in a text field and scrolls
  sideways; a double click on an error shows its node. It survives Stop. The preview itself only says that there is an error.
* Animations panel (Designer, next to the files): the list of animations and a timeline. With Record on, a change in the
  Inspector or a drag in the Viewport sets a key at the playhead and leaves the usual look alone; the diamond in an
  Inspector row sets or removes a key without recording. Keys are dragged, `Delete` removes the selected one. The badge
  above the preview names the shown moment and returns to the usual look.
* XAML mode: typing opens completion (widgets, properties with descriptions, values, `{Param}`/`{Var}`/`{Raise}` of a
  fitting type, graph node pins), `Ctrl+Space` opens it by hand. Resting the pointer on a word explains it and, on an
  error, offers fixes; `F8`/`Shift+F8` visit problems, `Alt+Enter` opens the fixes of the line. The text becomes the
  document after a pause (`EditorSession.deferText`/`flushText`). The caret selects the widget and the selection moves
  the caret; a row in Problems opens its place in the text. Any `CodeEditor` gets the same from `CompletionProvider`,
  `CodeHoverProvider` and `CodeActionProvider`; `xaml.text.XamlAssist` implements them for XAML.
* Graph shortcuts: a wire dropped on empty space lists only the nodes it fits and connects the chosen one, double click
  on a wire adds a bend, `C` puts a comment around the selection, `Ctrl+E` collapses it to a function,
  `Ctrl+C/X/V/D` copy between graphs and documents.
* The graph follows the Unreal Blueprint editor (`NodeGraphControls.UNREAL` in `core`, opt-in for any `NodeGraph`): left
  drag selects an area (Shift adds, Ctrl toggles) and the group moves together with its comments, right drag pans and a
  right click opens the palette or the node, pin or wire menu, the wheel zooms in steps. `Alt`+click breaks wires,
  `Ctrl`+drag on a pin moves them, wires can start from inputs. `Q` straightens, `Shift+W/A/S/D` aligns, `Home` frames,
  `B`/`S`/`F`/`D`+click adds Branch, Sequence, For each, Delay.
