# Components

Build portable UI from typed element factories, reusable components, and styled scopes. Everything in this guide belongs to `dev.nthings.tessera.core`, `dev.nthings.tessera.components`, and `dev.nthings.tessera.css` and renders identically in static pages and [browser roots](browser-rendering.md).

The snippets assume the [short imports](getting-started.md#import-the-api). For static document assembly such as raw HTML, deferred content, outlines, and footnotes, see [Documents](documents.md). For multi-axis data tables, see [Tables](tables.md). Run `tessera api <query>` to look up public types, methods, and component parts.

## Compose elements

`Elements` provides typed factories such as `div(...)`, `h1(...)`, `p(...)`, `blockquote(...)`, `a(href, text)`, and `input(InputType)`. Zero-arg factories return mutable `TagElement` builders for chaining attributes and styles; container and text overloads build common markup concisely, and text is always HTML-escaped.

```java
var content = main(h1("Build status"), p("All checks passed."));
```

Use `fragment(...)` to group siblings without emitting a wrapper tag:

```java
ul(fragment(li("One"), li("Two")));
```

Special tags and namespaces follow strict validation rules:

- **Other HTML tags**: Use `Elements.el(HtmlTag.TIME)` for standard tags without a dedicated factory.
- **Custom elements**: Use `Elements.custom("my-widget")`. Names must begin with a lowercase ASCII letter, include a hyphen, and use only lowercase ASCII letters, digits, `.`, `_`, and `-`. Check additional reserved names against the HTML specification. Contribute its ES module from a document component as described in [Documents](documents.md#contribute-a-page-script).
- **Generic attributes**: Attribute names allow only ASCII letters, digits, `-`, `_`, `.`, and `:`.
- **Inline SVG**: Use `Icon.svg(width, height)` with `Elements.el(SvgTag.PATH)` children to build structured SVG nodes that work in both static HTML and DOM reconciliation. Place SVG shapes inside an `svg` root and keep HTML tags outside SVG; mismatches report `svg-namespace`. `SvgTag` covers `g`, shapes, `text`, `tspan` and `textPath`, `title` and `desc`, `defs`, `symbol` and `use`, gradients and `stop`, `clipPath`, `mask`, `pattern`, `marker`, and `filter` with common filter primitives.
- **Formulas**: Build MathML from `Elements.el(MathTag.MATH)`, as in [Write a formula](#write-a-formula).
- **Line icons**: `Icon.stroked(size, shapes...)` builds a Lucide-style icon on a 24-unit grid, stroked in `currentColor` and hidden from assistive technology, from `Icon.path`, `circle`, `ellipse`, `line`, `rect`, `polyline`, and `polygon`. Pass a Lucide icon's shapes to define your own set. Name an icon that carries meaning with `.ariaHidden(false).role(Role.IMG).ariaLabel(...)`.
- **Script safety**: Portable builders have no `<script>` factory, reject inline event handlers (`on*`) and `srcdoc` attributes in any letter case, and report `javascript:` URLs as `script-url`.

### Write a formula

`MathTag` has the elements of MathML Core, which both browsers render without a script:

```java
import static dev.nthings.tessera.core.MathTag.*;

var energy = div(el(MATH).attr("display", "block").children(
    el(MI).text("E"), el(MO).text("="), el(MI).text("m"),
    el(MSUP).children(el(MI).text("c"), el(MN).text("2"))));
```

| Need | Use |
| --- | --- |
| A formula within a sentence | `MATH` without `display` |
| A formula on a line of its own | `display="block"`, in a `div` or `p` of its own. In `Prose` and `DocLayout`, that element scrolls when the formula is wider than the text |
| A formula that Firefox must not break across lines | One `MROW` as the only child of `MATH` |
| A name, a number, an operator or words | `MI`, `MN`, `MO` or `MTEXT`. Only these and `MS` may contain HTML, such as a link |
| Several elements as one part, such as a numerator | `MROW` |
| The TeX source beside the formula | `SEMANTICS` with the formula and an `ANNOTATION`. Browsers do not show it and site search skips it |

Elements outside their place report `math-namespace`. Brackets and roots grow with their content only in a font with a mathematics table, such as Cambria Math or STIX Two Math. Publish one and set it on the formula with `fontFamily` if your readers' systems may lack it.

### Place any content in any parent

Elements, components, scopes, [document content](documents.md) and [live content](browser-rendering.md) are all `Content`. Pass any of them to any element or component, without an adapter:

```java
Callout.of(Callout.Kind.NOTE, Footnote.of("Tested on Linux.").reference());
Card.of("Order").actions(Button.of("Cancel").onClick(this::cancel));
```

Where content can run is checked when the page or browser root is built:

| Content | Static page | Browser root |
| --- | --- | --- |
| Elements, `Component`, `Scope`, and the built-in components of this guide | Yes | Yes |
| `Documents`, `DocumentComponent`, `DocumentScope`, and `document.components` | Yes | Reports [`document-only-content`](rules.md#document-only-content) |
| Elements with `onClick`, `bindValue` or `bindChecked`, `LiveElement`, `LiveComponent`, `LiveScope`, `Live.effect`, and live adapters | Only as the [initial state of a view](browser-rendering.md#show-the-view-before-it-starts). Anywhere else, reports [`live-outside-root`](rules.md#live-outside-root) | Yes |

A value passed to a parent is read when the page or root is built, so later edits to an element still show. Use `copy()` to keep a version apart from later edits, as in the [capture example](../examples/static/example/Capture.java).

## Choose a component contract

A contract decides which context a component receives and where the component can run. Whatever the contract, its [content goes into any parent](#place-any-content-in-any-parent).

| Contract | Package | Context | Expansion result | Purpose |
| --- | --- | --- | --- | --- |
| `Component` | `core` | `ViewContext` | Any `Content` | Portable composition in the caller's identity scope |
| `Scope` | `core` | `ViewContext` | One `TagElement` host | Portable component with its own CSS scope and identity namespace |
| `ScopedComponent<C>` | `components` | `ViewContext` | One `TagElement` host | Fluent portable builder with typed defaults and caller overrides |
| `DocumentComponent` | `document` | `DocumentContext` | Any `Content` | Static document assembly; see [Documents](documents.md) |
| `DocumentScope` | `document` | `DocumentContext` | One `TagElement` host | Scoped component for static document assembly |
| `LiveComponent` | `browser` | `LiveContext` | Any `Content` | Browser view with live handlers, bindings, or effects; see [Browser rendering](browser-rendering.md) |
| `LiveScope` | `browser` | `LiveContext` | One `LiveElement` host | Scoped browser component with a live host |

A `Component` can be a concise lambda:

```java
Component notice = context -> p().text("Build completed");
```

A `Scope` can be a Java record. This example also appears in [Guide.java](../examples/static/example/Guide.java):

```java
public record MetricCard(String id, String title, String value) implements Scope {
  @Override
  public String scopeId() {
    return id;
  }

  @Override
  public void configureScope(ScopeStyle scope) {
    scope.root(
        s ->
            s.p(Tokens.SPACE_5)
                .rounded(Tokens.RADIUS_XL)
                .bg(Tokens.SURFACE_CARD)
                .border(Border.hairline(Tokens.BORDER_SUBTLE)));
  }

  @Override
  public TagElement expand(ViewContext context) {
    return div().children(h2().text(title), p().text(value));
  }
}
```

### Scope hosts, names, and state

`Scope.expand(ViewContext)` returns the scope's single `TagElement` host. Expansion stamps `data-scope` and `data-scope-id` directly onto that host without inserting an extra `<div>`. Author the exact HTML tag the parent content model expects, such as `<ul>` for a list scope or `<tr>` for a table row. Place nested scopes inside the host; each keeps its own markers, and outer scope styles stop at nested scopes.

- `scopeName()` defaults to the kebab-cased class name (such as `metric-card`) and drives `data-scope` and CSS scoping. The compiler appends a content hash suffix to `data-scope` (such as `metric-card-<hash>`), so target `data-scope-id` (or `[data-scope^="metric-card-"]`) in tests and selectors. Override `scopeName()` on anonymous implementations to avoid `unstable-scope-name`.
- `scopeId()` names an instance inside its enclosing scope. The default (`null`) generates `<scopeName>-<n>` in encounter order. Supply an explicit ID when links must stay stable or when the scope contains [keyed items](#key-list-items-that-move).
- `ViewContext.state(StateKey)` stores state for one expansion (one compiled page or one attempted browser render; a rejected render discards it). Keep expansion free of shared mutable application state because site compilation expands routes concurrently, and never retain the context for asynchronous work.
- `ViewContext.report(rule, message, fix)` records a located diagnostic that fails the expansion.

## Use built-in components

Built-in portable components are final classes with static factories for required arguments and fluent configuration methods. Place them with `child(...)` or `children(...)`.

| Category | Components |
| --- | --- |
| Prose and code | `Prose`, `CodeBlock`, `Formatting`, `Heading`, `Section` |
| Status and notices | `Badge`, `Callout`, `ScrollProgressBar` |
| Navigation | `Breadcrumbs`, `NavTabs`, `DocPager`, `StickyHeader` |
| Dialogs and popovers | `Modal`, `Drawer`, `Dropdown` |
| Forms and search | `Forms`, `Field`, `Select`, `SearchPalette` |
| Actions | `Button`, `CopyButton`, `ColorSchemeToggle`, `ColorSchemeSelect` |
| Data and cards | `DataTable`, `TableColumn`, `TableColumns`, `TableOrder`, `TableGrid`, `Card`, `CardGrid` |
| Layout and disclosure | `Grid`, `Image`, [`Picture`](sites.md#change-composition-with-the-viewport), `Lists`, `DescriptionList`, `StepList`, `Accordion`, `ContentTabs`, `Carousel` |

Document-only components (`CodeControls`, `DocLayout`, `Footnote`, `Footnotes`, `HeroImage`, `SocialMeta`, `TableOfContents`) live in `dev.nthings.tessera.document.components` and are covered in [Documents](documents.md).

`CodeBlock.language(name)` labels the block and colors its syntax for Java, JavaScript, TypeScript, JSON, CSS, HTML and XML, shell, YAML, Python, and SQL. The lexer runs at compile time, so the page ships colored `<span>` elements and no script; other languages stay plain. `plain()` leaves out the line numbers and the language label for a short sample, and `wrapped()` breaks long lines instead of scrolling them.

`CodeBlock.source()` returns the listing with LF line endings. Blank lines, one-space lines and trailing newlines remain distinct. For optional Copy and Wrap buttons see [document code controls](documents.md#copy-and-wrap-code).

`CodeBlock.annotate(start, end, element)` puts a part of the code inside an element, such as a link to the documentation of a name. The offsets count characters from the start of the source. An annotation stays on one line and does not overlap another one, and the syntax colors stay:

```java
var source = "var wait = Duration.ofSeconds(5);";
var start = source.indexOf("Duration");
CodeBlock.of(source)
    .language("java")
    .annotate(start, start + 8, a("/time/").tooltip(tip -> tip.text("An amount of time")));
```

Factories encode required structure, such as `Grid.autoFit(minWidth, ...)`, `Grid.columns(count, ...)`, `CodeBlock.of(source)`, and `CodeBlock.ofLines(...)`. Apply optional configuration conditionally with `onlyIf(condition, x -> ...)` or `ifPresent(value, (x, v) -> ...)`.

Across built-in components, shared conventions apply:

- `Tone` selects semantic colors (`NEUTRAL`, `ACCENT`, `INFO`, `SUCCESS`, `WARNING`, `DANGER`).
- `Size` (`SM`, `MD`, `LG`) scales buttons and badges.
- `Link(href, label)` represents navigation entries.
- `label` sets an accessible name, `title` sets a visible heading, `description` supplies secondary text, and `actions(...)` adds footer actions.
- Bundled icons are structured SVG; pass portable icons such as `Icon.stroked(...)` to slots like `Badge.icon(...)`.
- Components that own a tag, such as `Image`, expose it through `element(...)` for custom styles, ARIA, or references.

### Translate built-in texts

Components that add text of their own use English. Replace it where the page is in another language:

| Component | Methods |
| --- | --- |
| `Callout` | `title(...)` |
| `Breadcrumbs`, `DocPager` | `label(...)`, and `linkContent(...)` for the hints of the pager |
| `Heading` | `permalink(name)` |
| `Carousel` | `controlLabels(previous, next, slide)`, before `previousButton()` and `nextButton()` |
| `SearchPalette` | `label`, `inputLabel`, `resultsLabel`, `closeLabel`, `placeholder`, `triggerLabel`, `emptyContent`, `footerContent` |
| `CopyButton` | `label`, `copiedLabel`, `failedLabel` |
| `ColorSchemeSelect` | `labels(system, light, dark)` |
| `CodeControls` | `copyButton(copy -> copy.label(...))`, `wrapButton(label)` |
| `Footnotes` | `title(...)`, `referenceLabels(...)`, `backlinkLabels(...)` |

Markdown has [settings for the texts it adds](markdown.md#typography-and-added-texts).

### Customize a scoped component

Call `scopeStyles` on a scoped built-in to adjust one instance. Use a `ComponentStyle.Block<C>` to share one treatment across instances of component `C`. For example, a compact tab set can show icons and place a command directly below its tab list.

```java
ComponentStyle.Block<ContentTabs> compact = scope ->
    scope.root(s -> s.border(Border.none()))
        .part(ContentTabs.TAB_LIST, s -> s.p(px(4)))
        .part(ContentTabs.TAB, s -> s.gap(px(6)))
        .part(ContentTabs.SELECTED_TAB, s -> s.fontWeight(700))
        .part(ContentTabs.PANEL, s -> s.p(zero()));

var command = CodeBlock.of("tool init").plain()
    .scopeStyles(scope -> scope
        .root(s -> s.my(zero()))
        .part(CodeBlock.LINE, s -> s.px(px(12))));

var tools = ContentTabs.of("Tools")
    .scopeStyles(compact)
    .tab("init", "Initialize", Icon.stroked(16, Icon.path("M5 12h14M12 5v14")), command)
    .tab("help", "Help", p("Choose a project directory."));
```

Each callback runs after the built-in rules, in registration order. Matching selectors extend the same rule and later declarations replace earlier values for the same property. The usual cascade still applies to different selectors. Element utilities have priority over scoped rules. Scopes stop at nested components, so the code block above controls its own line padding. Identical finished scopes share one CSS block.

Use `scope.part` with a part published by that component. This also works inside `scope.on` for media and container queries. Passing a code line to a tab set is a compile error. For markup that has no published part, `scope.select` accepts a trusted selector string.

`Breadcrumbs` publishes `LIST`, `ITEM`, `LINK`, `CURRENT` and `SEPARATOR`. Use decorative content for a replacement separator so it stays out of each link's accessible name. The last link keeps `aria-current="page"`.

```java
Breadcrumbs.of(new Link("/", "Home"), new Link("/guide", "Guide"))
    .scopeStyles(s -> s
        .part(Breadcrumbs.SEPARATOR, mark -> mark.content(CssContent.decorative("›")))
        .part(Breadcrumbs.CURRENT, link -> link.fontWeight(700)));
```

Run `tessera examples check trail` to check the [complete trail](../examples/static/example/Trail.java). For the document outline, see [Style a compact outline or a sidebar](documents.md#style-a-compact-outline-or-a-sidebar).

`Callout` exposes `HEADER`, `ICON` and `CONTENT`. `ContentTabs` exposes `TAB_LIST`, `TAB`, `ICON`, `LABEL`, `SELECTED_TAB`, `DISABLED_TAB`, `PANEL` and `UNDERLINE`. `CodeBlock` exposes `HEADER`, `TOOLBAR`, `PRE`, `LINE` and `HIGHLIGHTED_LINE`. If you hide the underline, give the selected tab another visible cue such as a pill border. Forced colors can make all borders look alike. Keep the selected label distinct with `.on(Media.FORCED_COLORS, s -> s.underline())` on its rule. Check contrast and keyboard focus after changing colors.

When one part reflects the state of its parent, use `whenParent`. This keeps each icon paired with its own tab through keyboard selection and live updates. `ContentTabs.LABEL` matches the element roots of a custom label. Default text inherits styles from `TAB`. The same API works on accordion summaries and bodies, callout icons and pager titles and hints.

```java
ContentTabs.of("Mode").scopeStyles(s -> s
    .part(ContentTabs.ICON, icon -> icon.opacity(0.6))
    .part(ContentTabs.ICON.whenParent(State.SELECTED, State.FOCUS_VISIBLE),
        icon -> icon.opacity(1)));
```

### Share variants and sizes

Use a `StyleRecipe` when instances share a base but vary independently in appearance and size. Both choices are enums. A site can define its own values or reuse `Variant` and `Size`.

```java
enum Treatment { LINE, PILL }
var tabs = StyleRecipe.component(ContentTabs.class, Treatment.LINE, Size.MD,
        scope -> scope.part(ContentTabs.TAB, tab -> tab.fontWeight(500)))
    .variant(Treatment.LINE, scope -> scope.part(ContentTabs.SELECTED_TAB, tab -> tab.underline()))
    .variant(Treatment.PILL, scope -> scope
        .part(ContentTabs.UNDERLINE, line -> line.hidden())
        .part(ContentTabs.SELECTED_TAB, tab -> tab.rounded(Tokens.RADIUS_FULL)
            .bg(Tokens.SURFACE_CARD).fontWeight(700)))
    .size(Size.SM, scope -> scope.part(ContentTabs.TAB, tab -> tab.p(Tokens.SPACE_2)))
    .combination(Treatment.PILL, Size.SM, scope ->
        scope.part(ContentTabs.TAB, tab -> tab.px(Tokens.SPACE_3)));

var mailbox = ContentTabs.of("Mailbox")
    .scopeStyles(tabs.resolve(Treatment.PILL, Size.SM))
    .tab("sent", "Sent", p("Sent messages"))
    .tab("trash", "Trash", p("Deleted messages"));
```

The base runs first, followed by the selected variant, size and exact combination. An omitted rule adds nothing. Repeated registrations for the same choice compose in call order. Normal cascade and selector specificity still apply. Each registration returns a new recipe. Keep the returned value when extending a shared one.

Use `defaults()`, `forVariant(value)` or `forSize(value)` to use one or both defaults. Apply the resolved block with `scopeStyles`, or with `scope.styles(block)` inside a media or container query. Only applied choices contribute CSS.

Derive a second recipe when a section of the site needs different defaults. A part's
`styles` method turns a declaration block into a reusable treatment of that part.
Java infers its component owner, so a tab preset cannot accidentally style a code block.

```java
var compact = tabs.withDefaults(Treatment.PILL, Size.SM)
    .base(ContentTabs.TAB.styles(t -> t.fontWeight(550)));
var emphasis = ContentTabs.SELECTED_TAB.styles(t -> t.fontWeight(800));
var tools = ContentTabs.of("Tools")
    .scopeStyles(compact.defaults())
    .scopeStyles(emphasis);
```

`base` extends the original base before the variant, size and combination, even when called
last. `withDefaults` also changes the omitted choice in `forSize` and `forVariant`. Neither
operation changes `tabs`. For a local override, apply a second block to the same part after
the recipe. CSS specificity still governs different selectors.

For a single element, use `StyleRecipe.element`. `Button` and `Badge` implement `Styled`, so the same blocks and fluent properties work on both controls and ordinary elements. Controls run style callbacks when configured and merge the declarations after their built-in styles. These choices control your own declarations independently of a button's built-in size and variant. Use `unstyled()` on a button to start from its native appearance.

```java
var controls = StyleRecipe.element(Variant.OUTLINE, Size.MD, s -> s.fontWeight(600))
    .variant(Variant.OUTLINE, s -> s.border(Border.hairline(Tokens.BORDER_SUBTLE)))
    .size(Size.SM, s -> s.p(Tokens.SPACE_2));
var save = Button.of("Save").unstyled().styles(controls.forSize(Size.SM));
```

### Build a component with caller overrides

Extend `ScopedComponent<C>` for a fluent component with the same `scopeId`, `scopeStyles`,
`onlyIf`, `ifPresent` and `unstyled` calls as a customizable built-in. Use a named class so
Tessera can derive a stable scope name. Return `this` from `self()` to keep fluent calls typed.

```java
public final class Status extends ScopedComponent<Status> {
  public static final ComponentPart<Status> TEXT =
      ComponentPart.of(Status.class, ":scope > span");

  @Override public Status self() { return this; }

  @Override protected TagElement buildHost(ViewContext context) {
    return div(span("Ready"));
  }

  @Override protected void defaultStyles(ComponentStyle<Status> styles) {
    styles.part(TEXT, t -> t.fontWeight(500));
  }
}
```

Keep required markup, semantics and behavior in `buildHost`. Tessera calls it for every
placement and uses the returned tag as the host. Put optional presentation in
`defaultStyles`. The component applies caller blocks in registration order after defaults.

```java
var emphasis = Status.TEXT.styles(t -> t.fontWeight(700));
var ready = new Status().scopeId("sync").scopeStyles(emphasis);
var minimal = new Status().scopeStyles(emphasis).unstyled();
```

Both labels use weight 700. The second instance skips the default block entirely.
Run `tessera api "design system"` or `tessera examples check metric` for a
[complete component with variants and sizes](../examples/static/example/Metric.java).

### Publish parts on your own component

Put each trusted selector in a constant on the component that owns the markup. Give your component a `ComponentStyle.Block<Notice>` for caller refinements. In `configureScope`, bind the scope to the same owner and apply those refinements after your defaults.

```java
public static final ComponentPart<Notice> TITLE =
    ComponentPart.of(Notice.class, ":scope > h2");

@Override
public void configureScope(ScopeStyle scope) {
  ComponentStyle.of(Notice.class, scope)
      .part(TITLE, s -> s.fontWeight(600))
      .styles(styles);
}
```

Callers use `s.part(Notice.TITLE, t -> t.fontWeight(800))`. If you change the heading markup, update the selector with it. The class argument fixes the owner type for Java's type checker. The selector follows the same trust rules as `ScopeStyle.select`. Keep it in author code and never interpolate user input.

Run `tessera examples check notice` to compile the [complete component](../examples/static/example/Notice.java) in a separate module and on the classpath.

### Own the presentation

The [tabs example](../examples/static/example/Tabs.java) styles the selected icon with `ICON.whenParent(State.SELECTED)` and puts the keyboard focus ring on `TAB` with `State.FOCUS_VISIBLE`. Run `tessera examples check tabs`.

Use `unstyled()` when your design supplies a component's entire visual treatment. It skips the default theme, including decorative effects. Browser defaults, document styles, structural rules and your own children and `scopeStyles` still apply. Supply visible focus and selected states. Use `andThen` to combine reusable styles in order.

```java
ComponentStyle.Block<ContentTabs> row = s -> s
    .part(ContentTabs.TAB_LIST, b -> b.flex())
    .part(ContentTabs.SELECTED_TAB, b -> b.underline());
var inbox = ContentTabs.of("Mailbox")
    .unstyled()
    .scopeStyles(row.andThen(compact))
    .tabLabel(tab -> span(tab.label()).attr("data-mailbox", tab.key()))
    .tab("sent", "Sent", p("Sent messages"))
    .disabledTab("trash", "Trash", p("Deleted messages"));
```

A `Slot<T>` returns fresh portable content on each render. You can also use slots with the default theme. The component keeps the enclosing control, its references and its behavior. Keep interactive elements outside a button or link; the compiler reports [`nested-interactive`](diagnostics.md#accessibility-rules) otherwise. Include the original label in the visible wording when the host uses it as its accessible name.

| Component | Slot input | What stays under component control |
| --- | --- | --- |
| `ContentTabs.tabLabel` | Key, label and disabled flag | Tab buttons, panels, keyboard handling and fallback before upgrade. Style live selection via `SELECTED_TAB` and disabled buttons via `DISABLED_TAB`. |
| `Accordion.summaryContent` | Title | Native details and named summary. The slot replaces the chevron too. |
| `NavTabs.linkContent` | Link and current flag | Destination, accessible name and current page marker |
| `DocPager.linkContent` | Link and next flag | Destination and direction. Include the localized direction and link name in your content. |
| `Dropdown.triggerContent`, `itemContent` | Trigger label, or item label and command flag | Popover positioning, commands, links, names and shortcut hints |
| `Modal` and `Drawer` · `titleContent`, `closeContent` | Title or final close label | Dialog naming, dismissal and drawer docking |
| `ColorSchemeToggle.choiceContent` | System, light or dark choice | Switching choices and updating the button name |
| `SearchPalette.triggerContent`, `resultContent`, `emptyContent` | Trigger label, grouped item, or default no-match message | Shortcut and dialog wiring, result links, filtering, focus and the status region |

Configure `unstyled()` before creating external triggers. A trigger captures the configuration at creation time. You can also call `Button.unstyled()` directly. The button keeps its type, accessible name, command, disabled and busy states. Supply your own busy indicator. Use `Dropdown.OPEN_PANEL` for an open menu's layout so a display rule cannot force the closed popover into view, `Dropdown.OPEN_TRIGGER` to style the trigger while its menu is open, and `Dropdown.positionArea(...)` to place the panel relative to its trigger. Use `StickyHeader.SURFACE` to customize the header surface. `Modal`, `Drawer` and `SearchPalette` stay hidden while closed even when their root sets a display.

### Offer a native color scheme picker

Use `ColorSchemeSelect.of("Theme").labels("Auto", "Light", "Dark")` to let visitors choose directly. The native select and `ColorSchemeToggle` share one saved preference. On a static page either control alone includes the script that restores it before the first paint. The default cycle starts at system, then offers light and dark. Choosing system in that cycle clears the saved preference. Use `scopeStyles` with `ColorSchemeSelect.CONTROL` to style the select, or `animated()` to opt into the same reduced-motion-aware transition as the button.

For a dark-first page with two choices, use the same order on every picker. The first choice controls cold paint and the fallback for an unavailable or unsupported saved value. An action label names the **next** choice. The select labels name the options themselves.

```java
import static dev.nthings.tessera.components.ColorSchemeToggle.Choice.*;

// Inside the page layout
var toggle = ColorSchemeToggle.of()
    .choices(DARK, LIGHT)
    .actionLabel(next -> next == LIGHT ? "Use light theme" : "Use dark theme");
var picker = ColorSchemeSelect.of("Theme").choices(DARK, LIGHT);
```

The compiler reports conflicting policies on a page. The built-in script synchronizes pickers, other tabs and restored pages. When storage is blocked the current page retains the choice.

### Customize search results

```java
var palette = SearchPalette.of()
    .triggerLabel("Find articles")
    .triggerContent(label -> span(label))
    .resultContent(result -> span(result.item().title()))
    .emptyContent(message -> span("No matching articles"))
    .footerContent(span("Use the arrow keys to navigate"))
    .item("Guides", SearchPalette.Item.of("/coffee/", "Coffee").withDescription("Espresso"));
```

Typing “espresso” still finds Coffee in static HTML and in `LiveSearchPalette`. For custom results the search uses the group, title, description and badge, including fields omitted from the slot. Added decoration stays out of the search text. The link keeps its title, description and badge as its accessible name, as in the default layout. Searchable text is public in the generated page.

`resultContent` applies to links added with `item`. The static script creates fetched index results in the browser. Use `SearchPalette.RESULT` for both kinds, `AUTHORED_RESULT` for the links you supply and `INDEXED_RESULT` for fetched links. Apply shared styles first, then the more specific refinements. Filtering always uses the authored group, title, description and badge. If a delayed index replaces a focused fallback link, focus returns to the search box. Use `RESULT_TITLE` and `DESCRIPTION` for the default result layout, and `MATCH` for the matched text in the description of a fetched link. The unstyled palette has a plain trigger and close button and leaves out the footer unless you supply one.

## Style a field and its select

`Field` owns `LABEL`, `HINT` and `ERROR`. A nested `Select` keeps its own scope ID and
styles when wrapped in a field. Apply the option preset to the select before passing it
to the field. `PICKER`, `ICON` and `CHECKMARK` target customizable select pseudo-elements
in browsers that support them.

```java
var region = Select.of("region")
    .option("br", "Brazil").option("ca", "Canada")
    .scopeStyles(Select.OPTION.styles(s -> s.fontWeight(550)));
var field = Field.of("Region", region)
    .hint("Where you live")
    .scopeStyles(Field.LABEL.styles(s -> s.fontWeight(700)));
```

## Set form defaults

Declare initial form state directly on portable controls. Static pages emit matching HTML defaults, browser roots initialize native defaults on first mount, and native form reset returns each control to those defaults.

```java
var name = Forms.input("name", InputType.TEXT).initialValue("Ada");
var notes = Forms.textarea("notes", 3).initialValue("Draft notes");
var updates = Forms.switchInput("updates").initialChecked(true);
var region =
    Select.of("region").initialValue("br").option("br", "Brazil").option("ca", "Canada");
var languages =
    select()
        .boolAttr("multiple")
        .initialSelectedValues("en", "pt")
        .children(option("en", "English"), option("pt", "Portuguese"));
```

Select defaults match option `value` attributes, or collapsed option text when no `value` attribute is present:

- A single select picks the first matching option in document order; a multiple select selects every match.
- Unmatched values leave the browser's native fallback active.
- Supply each default in one place. Do not combine `initialValue` with textarea child text, or `initialSelectedValues` with explicit `selected` attributes on options; conflicts report `initial-control-conflict`.

In a browser root, retained controls keep user edits across re-renders. Change a control's key to mount a fresh control with new defaults, or use [live form bindings](browser-rendering.md#bind-form-values) when application state owns the current value.

## Add buttons, commands, and disclosure controls

`Button` emits a native `<button>` element with `type="button"` by default. Call `submit()` for form submission, and use anchors (`Elements.a(...)`) for navigation.

```java
var confirm = Modal.of("Confirm");
var open = Button.of("Review").command(confirm.dialogRef(), BuiltinCommand.SHOW_MODAL);
var save = Button.of("Save").submit().variant(Variant.OUTLINE);
var close =
    Button.icon("Close", span().text("x"))
        .command(confirm.dialogRef(), BuiltinCommand.CLOSE);
```

`Modal.dialogRef()`, `Drawer.dialogRef()`, `Dropdown.panelRef()`, and `Carousel.trackRef()` expose target references for independent triggers. For carousels, `previousButton()` and `nextButton()` return buttons wired with `Carousel.PREVIOUS` and `Carousel.NEXT`, suppressing overlaid `::scroll-button` controls so external header buttons work in both Chromium and Firefox. Use `CopyButton.of(text)` for standalone clipboard copy buttons with polite live-region feedback. Built-in dialog commands require a `<dialog>` target, and popover commands require a `popover` attribute. For application scripts, `Command.custom("cart", "add", Map.of("data-sku", sku))` emits `command="--cart-add"` and its payload attributes against an existing target.

| Option | Effect |
| --- | --- |
| `Button.icon(label, icon)` | Shows only the icon, sets the button's accessible name, and hides the decorative icon from assistive technology |
| `Button.of(label, content...)` | Preserves an accessible name when visible button content differs |
| `disabled()`, `busy()` | Set independent disabled and busy states |
| `tooltip(...)` | Attaches a hover and focus tooltip; see [Browser support](browser-support.md#component-scripts) |
| `Modal.opened()` | Emits a non-modal initially open dialog |
| `Elements.dialog().closedBy(ClosedBy.ANY)` | Enables light dismissal on a native dialog; `CLOSE_REQUEST` and `NONE` restrict dismissal. `Modal` and `Drawer` always use `ANY` |

`ContentTabs.of(label).tab(key, label, content)` incorporates each tab key into tab and panel IDs. Blank keys throw `IllegalArgumentException`, and duplicate keys report `duplicate-tab`. On static pages, its bundled module manages selection and keyboard focus; in browser roots, wrap it with [`LiveTabs`](browser-rendering.md#adapt-portable-widgets).

The text of a closed tab stays within reach. Find in page, a link to an element in the panel, and a [text fragment](https://developer.mozilla.org/en-US/docs/Web/URI/Reference/Fragment/Text_fragments) each select the tab that holds their target, and the [search index](sites.md#add-navigation-and-search) includes its prose. The panel of a disabled tab stays out of all four.

For a decorative icon before the visible label, use `tab(key, label, icon, content)` or `disabledTab(key, label, icon, content)`. The icon must be non-interactive. The text label names both the tab and its panel.

Call `onClick(action)` on a `Button` or any element to run Java code in a browser root. See [Mount a view](browser-rendering.md#mount-a-view) for this and the other handlers.

`TagElement`, `Button`, `Image` and `Picture` all implement `TagHost`. Each call to `toTagElement()` produces an independently editable tag with the current settings. `LiveElement.of` calls it once, so configure a button before you wrap it.

## Link elements with identity references

Create an `ElementRef`, bind it to a target element with `id(ref)`, and pass the same object to any invoker, label, ARIA relationship, or fragment link:

```java
var target = ElementRef.scoped("help");
var trigger = button().command(target, BuiltinCommand.SHOW_MODAL).text("Help");
var dialog = dialog().id(target).ariaLabel("Help").text("Contact support");
var body = main().children(trigger, dialog);
```

| Factory | Resulting DOM ID |
| --- | --- |
| `ElementRef.scoped("save")` | `save` at the root; `toolbar--save` inside a scope with ID `toolbar` |
| `ElementRef.page("installation")` | `installation` regardless of enclosing scopes; intended for public fragments |
| `ElementRef.anonymous()` | Compiler-assigned `<tag>-<n>` within the current scope |
| `element.ref()` | The element's existing reference, or a newly bound anonymous reference |

References use object identity: two separate `ElementRef.scoped("help")` calls do not target the same element. Unbound references report `unbound-reference`. Multiple references may alias one element, but named references requesting different IDs report `conflicting-element-id`.

Use `id(ElementRef)` on elements and scope-free components such as `Button`. Scoped built-in components take `scopeId(String)` for their instance namespace: `Modal.of("Help").scopeId("help")` binds its dialog to `help--dialog` at the root.

## Key list items that move

Assign stable keys with `key(String)` to list items that can be inserted, removed, or reordered when they bind IDs, hold references, or preserve browser DOM state:

```java
var list = ul().id(ElementRef.scoped("posts"));
for (var post : posts) {
  var title = ElementRef.scoped("title");
  list.child(
      li()
          .ariaLabelledBy(title)
          .children(h2().id(title).text(post.title()), a(post.url()).text("Read"))
          .key(post.slug()));
}
```

Keying rules apply consistently in static and live output:

- `key(...)` works on elements, components, and scopes without emitting wrapper markup.
- Keys compare exactly among siblings. Duplicate sibling keys report `duplicate-key`, and blank keys throw `IllegalArgumentException`.
- Every enclosing scope around keyed content must declare an explicit `scopeId()`. Encounter-order scope prefixes can shift when siblings change, so keyed content inside one reports `generated-scope-id`.
- Two keyed lists in the same scope that reuse keys and scoped names need distinct named owner elements (such as `posts` above); otherwise their IDs collide and report `duplicate-id`.

## Declare roles and accessibility states

Use `role(Role)` and typed `aria*` methods to express semantics. Generic `attr`, `boolAttr`, and `removeAttr` reject `id`, `role`, and `aria-*` so all accessibility attributes stay checked.

```java
a("/guide/").ariaCurrent(AriaCurrent.PAGE).text("Guide");
```

Give repeated landmarks distinct names with methods like `Breadcrumbs.label(...)` and `DocPager.label(...)`, and align `Card.headingLevel(...)` with the surrounding document outline. See [Diagnostics](diagnostics.md#accessibility-rules) for checked rules and [Browser verification](development.md#browser-verification) for runtime accessibility audits.

Continue with [Tables](tables.md), [Documents](documents.md), or [Styling](styling.md).
