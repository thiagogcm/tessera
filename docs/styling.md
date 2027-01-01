# Styling

Style elements with typed CSS values, scopes with `ScopeStyle`, and applications with shared design tokens in `Theme`. The styling APIs live in `dev.nthings.tessera.css`, apart from `ComponentStyle`, `ComponentPart` and `StyleRecipe` in `dev.nthings.tessera.components`. They produce identical cascade behavior in static pages and [browser roots](browser-rendering.md).

Run `tessera api <query>` (for example `tessera api NamedTracks` or `tessera api DesignToken.Shadow`) to find typed setters and helpers before dropping down to `css(property, value)`.

## Set a theme

Built-in components reference CSS custom properties defined by `Tokens`. Start from `Theme.defaults()` and retain the returned immutable `Theme` from each `with(...)` call:

```java
var theme =
    Theme.defaults()
        .with(Tokens.FONT_BODY, FontStack.of(FontStack.named("Georgia"), FontStack.Generic.SERIF))
        .with(Tokens.DENSITY, CssNumber.of(0.8))
        .with(Tokens.RADIUS_XL, rem(1))
        .with(Tokens.CONTROL_FG, Tokens.ACCENT_TEXT);

var site = Compiler.forSite().withTheme(theme).compile(siteDefinition);
var page = Compiler.forPage().withTheme(theme).compile(document);
```

Each token accepts only values from its own category: color, length, duration, easing, font family, number, shadow, or image. Because tokens are valid values of their own category, one token can alias another (such as `CONTROL_FG` referring to `ACCENT_TEXT`). Define application tokens with category records, such as `new DesignToken.Color("brand", CssColor.oklch(60, 0.2, 300))`, `new DesignToken.Shadow("card-shadow", CssShadow.lightDark(lightStack, darkRing))`, or `new DesignToken.Image("button-bg", CssImage.lightDark(lightGrad, darkGrad))`, then register them with `theme.with(token, value)`.

Register `CssShadow.lightDark(...)` and `CssImage.lightDark(...)` pairs with `Theme.with`. A pair can occupy one layer of a `CssImage.of(...)` stack. Page, nested and mounted themes follow the reader’s explicit scheme choice, falling back to the system preference. A locked theme always uses its selected branch, even alongside another mounted theme. An image pair also works in any other style, such as `backgroundImage(CssImage.lightDark(day, night))`. A shadow pair needs a token, because CSS has no `light-dark()` for shadows: elsewhere it emits its light value.

Token names accept `[A-Za-z0-9_-]` and cannot start with `-`. Invalid names throw immediately rather than being rewritten.

`Compiler.withTheme` and `BrowserRoot.mount` reject a theme whose text colors fall below WCAG AA contrast on the surfaces built-in components draw them on, in either color scheme; see [Theme contrast](diagnostics.md#theme-contrast). Override a color token with `CssColor.lightDark(light, dark)` so each scheme gets a readable value:

```java
var theme =
    Theme.defaults()
        .with(Tokens.ACCENT_PRIMARY, CssColor.lightDark("#15753a", "#3fb465"));
```

`lightDark` takes two hex strings, as above, or two `CssColor` values such as `CssColor.oklch(50, 0.16, 150)`.

| Family | Tokens | Default values or behavior |
| --- | --- | --- |
| Fonts | `FONT_BODY`, `FONT_MONO` | System UI and monospace stacks |
| Type scale | `FONT_SIZE_XS` through `FONT_SIZE_2XL` | `0.75`, `0.875`, `1`, `1.125`, `1.25`, `1.5` rem |
| Line height and tracking | `LINE_HEIGHT_BODY`, `TRACKING_NORMAL` | `1.5` and `0` |
| Spacing | `SPACE_1` through `SPACE_6`, `SPACE_8`, `SPACE_10`, `SPACE_12`; half steps `SPACE_0_5`, `SPACE_1_5`, `SPACE_2_5`, `SPACE_3_5` | Quarter-rem steps multiplied by `DENSITY` |
| Density | `DENSITY` | `1`; scales spacing and control padding without changing typography or motion |
| Controls | `CONTROL_PADDING_INLINE`, `CONTROL_FAMILY`, `CONTROL_FONT_SIZE`, `CONTROL_LINE_HEIGHT`, `CONTROL_TRACKING`, `CONTROL_FG` | Density-aware padding, body family, small type, body line height, normal tracking, primary text |
| Motion | `CONTROL_FEEDBACK_DURATION`, `OVERLAY_DURATION`, `DISCLOSURE_DURATION` | `150ms`, `200ms`, `250ms` |
| Corners | `RADIUS_SM`, `RADIUS_MD`, `RADIUS_LG`, `RADIUS_XL`, `RADIUS_FULL` | `0.25`, `0.375`, `0.5`, `0.75` rem; pill radius |
| Colors | `SURFACE_*`, `TEXT_*`, `ACCENT_PRIMARY`, `ACCENT_TEXT`, `BORDER_SUBTLE`, `STATUS_*` | Adaptive light and dark OKLCH colors |
| Syntax | `SYNTAX_COMMENT`, `SYNTAX_KEYWORD`, `SYNTAX_STRING`, `SYNTAX_CONSTANT`, `SYNTAX_TYPE`, `SYNTAX_FUNCTION`, `SYNTAX_PROPERTY`, `SYNTAX_TAG`, `SYNTAX_META` | Adaptive colors of highlighted `CodeBlock` source, checked for contrast on cards and highlighted lines |

Color tokens resolve through `light-dark()`, so the root's `color-scheme` picks every value. By default a theme uses `ColorScheme.LIGHT_DARK`: it follows the system preference until `<html>` carries `data-color-scheme="light"` or `data-color-scheme="dark"`. Use `theme.withColorScheme(ColorScheme.DARK)` or `theme.withColorScheme(ColorScheme.LIGHT)` to lock a site or section to one scheme; the [contrast check](diagnostics.md#theme-contrast) then covers only that scheme. For dual-scheme sites, place a `ColorSchemeToggle` to let readers pick: it cycles system, light, and dark, saves the choice in `localStorage`, and a page that places one restores the saved choice from a render-blocking `<head>` script before first paint.

`ColorSchemeToggle.animated()` changes the scheme in a view transition of type `color-scheme`, unless the reader prefers reduced motion. The page fades as one picture by default. Style the transition in the [document styles](#style-what-no-component-owns) for another effect:

```java
document.styles(ViewTransition.root().during("color-scheme")
    .incoming(Animation.of(uncover, CssDuration.ms(700), Easing.easeInOut())));
```

`Typography.LABEL` combines the control typography tokens used by field labels and callout titles alongside `CONTROL_FG`. Overriding `CONTROL_FONT_SIZE` changes those labels directly; overriding `FONT_SIZE_SM` also changes them while `CONTROL_FONT_SIZE` aliases `FONT_SIZE_SM`.

`Tone` supplies semantic roles (`NEUTRAL`, `ACCENT`, `INFO`, `SUCCESS`, `WARNING`, `DANGER`). Components map each tone to surface, border, and foreground tokens: `color()` paints fills, borders, and icons, `textColor()` paints text on the page, cards, and tints, and `onSolid()` paints labels on a solid fill. Tinted surfaces, such as tinted badges, callouts, and `highlight(tone)`, mix `color()` into the surface at fixed strengths that the [theme contrast check](diagnostics.md#theme-contrast) measures. `Callout.Kind` also picks a matching default icon and title.

### Change the theme inside a section

Derive a theme from the one you pass to the compiler or browser root. Apply it on the
container whose descendants should inherit the values:

```java
var compact = siteTheme.with(Tokens.DENSITY, CssNumber.of(0.75));
section().theme(compact).child(Button.of("Run"));
scope.root(s -> s.theme(compact));
```

The page or live render that uses the theme checks its contrast and reports a failure at
the element or scope that sets it. The rule sets all tokens in the supplied
theme so aliases and spacing formulas resolve on this container. Nested components inherit
the values. Siblings keep the surrounding theme. Reuse the same theme for repeated panels.
As with other styles, identical finished rules share CSS.

For a single property, `Elements.section().token(Tokens.RADIUS_MD, CssLength.px(2))`
writes only `--radius-md`. The value must match the token's category. This low-level
override does not check contrast or recompute aliases inherited from an ancestor.
Use a complete theme for density, color palettes and other changes with dependent tokens.
Neither operation paints a background. A complete theme also sets `color-scheme` to the schemes
it supports.

### Style what no component owns

`Compiler.withDocumentStyles(styles)` adds rules to every page for the `<html>` element, `body`, and pseudo-elements such as `::selection`:

```java
var site =
    Compiler.forSite()
        .withDocumentStyles(
            document ->
                document
                    .root(s -> s.scrollPaddingBlockStart(rem(5)))
                    .select("::selection", s -> s.bg(Tokens.ACCENT_PRIMARY)));
```

Select `::target-text` to restyle the phrase that a text fragment link leads to, such as a [search result](sites.md#add-navigation-and-search). By default it has a tint of the accent color.

The rules sit in the `base` layer without a scope, so any component or element style wins over them. `root(...)` styles the `<html>` element. A later call replaces the rules of an earlier one.

To keep multiple sets of rules, compose them before passing them to the compiler.
`andThen` runs both blocks on the same receiver in order. This works for `ScopeBlock`,
`StyleBlock`, `ComponentStyle.Block<C>` and `ElementBlock`.

```java
ScopeBlock headings = s -> s.select("h2", h -> h.fontWeight(650));
ScopeBlock links = s -> s.select("a", a -> a.underline());
var compiler = Compiler.forSite().withDocumentStyles(headings.andThen(links));
```

Inside a scope, use `scope.styles(headings).styles(links)` to mix presets with local rules.
Inside `scopeStyles`, use `onlyIf` and `ifPresent` to keep the component's part type through a conditional.

## Write typed declarations

`TagElement`, `Badge`, `Button`, `CopyButton`, `Heading`, `Image` and `Declarations` implement `Styled`. Write a declaration directly or reuse a `StyleBlock` with `styles(block)`. For a widget with multiple parts, use `scopeStyles` and choose a typed part.

```java
StyleBlock corners = s -> s.rounded(px(8));
var save = Button.of("Save").styles(corners);
var photo = Image.of("/coast.svg", "Lighthouse").dimensions(1080, 600).styles(corners);
var tabs = ContentTabs.of("Format").scopeStyles(s -> s.part(ContentTabs.SELECTED_TAB, corners));
```

See the complete [image crop](../examples/static/example/Crop.java) and [tabs](../examples/static/example/Tabs.java) examples.

```java
div()
    .p(Tokens.SPACE_4)
    .bg(Tokens.SURFACE_CARD)
    .border(Border.hairline(Tokens.BORDER_SUBTLE))
    .rounded(Tokens.RADIUS_XL)
    .gridColumns(TrackList.autoFit(rem(16)))
    .inlineSize(pct(100).minus(rem(2)));
```

| Need | Values and operations |
| --- | --- |
| Grid tracks | `TrackList`: `of`, `equal`, `autoFit` (emits `minmax(min(100%, min), 1fr)` so narrow containers never overflow), `subgrid`. `GridTrack`: `fr`, `flexible` (`minmax(0, 1fr)`), `minmax`, `minContent`, `maxContent`, `repeat`. `CssLength` implements `GridTrack`, including `auto()` |
| Dimensions and math | `CssLength`: `plus`, `minus`, `times`, `dividedBy`, `min`, `max`, `fluid`, `roundUp`, `dvw`, `dvh`, `anchor`. `CssLength` implements `GridTrack` directly, and `anchor(name, side)` reads an edge of a named `Anchor` |
| Durations | `CssDuration.ms(double)` and `CssDuration.of(java.time.Duration)` |
| Easings and motion | `Easing.ease()`, `Easing.steps(10)`, `Easing.cubicBezier(...)`, and `Spring.easing()`; `Animation` supports `repeat(int)`, `infinite()`, and `direction(Animation.Direction)`; `Animatable` includes `GRID_TEMPLATE_ROWS` |
| Colors | `CssColor`: `oklch`, `srgb(rgb[, alpha])`, `srgb(r, g, b[, alpha])`, `hex`, `parseHex`, `mix`, `mixTransparent`, `sameHue`, `lightDark`, `contrast`, `white`, `transparent`, `currentColor` |
| Shadows and filters | `Shadow.drop(...)`, `Shadow.inset(...)`, `Shadow.ring(...)`, `offsetX(...)`; `CssShadow.of(...)`, `none()`, `lightDark(...)`, and `DesignToken.Shadow`; `CssFilter`: `blur`, `brightness`, `contrast`, `saturate`, `grayscale`, `dropShadow`, `then` for `filter` and `backdropFilter` |
| Transforms | `Transform`: `scale`, `scaleX`, `scaleY`, `scale(x, y)`, `rotate`, `rotateX`, `rotateY`, `skew`, `perspective`, `translateX`, `translateY`, `then`; `transformOrigin(TransformOrigin)` or `(CssLength, CssLength)` |
| Images and shapes | `CssImage`: `linearGradient`, `repeatingLinearGradient`, `radialGradient`, `conicGradient`, `url`, `solid`, `of`, `none`, `lightDark`, and `DesignToken.Image` for `backgroundImage(...)`; `CssShape.polygon(...)` for `clipPath(...)` |
| SVG paint and refs | `fill`, `fillNone`, `stroke`, `strokeWidth`, `strokeDashes`, `strokeDashOffset` (accepting `CssLength` or unitless `double` for `pathLength="1"`), `stopColor`, `nonScalingStroke`; `TagElement` overloads `fill`, `stroke`, `clipPath`, `mask`, `filter` take `ElementRef` and emit `url(#id)`. `SvgTag` includes filter primitives (`FILTER`, `FE_GAUSSIAN_BLUR`, `FE_DROP_SHADOW`, `FE_MERGE`, ...) |
| Keyword properties | Enums such as `ColorScheme`, `FontStyle`, `TextTransform`, `TransformOrigin`, `FontStack.Generic.UI_SANS_SERIF`, `Overflow.AUTO`, `TextWrap.BALANCE`, `Cursor.POINTER`, `Appearance.NONE`, `Resize.VERTICAL` |
| Single-purpose helpers | Methods such as `contents()`, `justifySelfStart`/`Center`/`End`/`Stretch()`, `order(int)`, `textOverflowEllipsis()`, `underlineOffset(CssLength)`, `listStyleNone()`, and `tabularNums()` |
| Named CSS handles | Validated `Container`, `Group`, `Keyframes`, `ScrollTimeline`, `Anchor`, `Counter`, and `CustomProperty` |
| Grouped typography | `Typography` composes reusable text styles |

Selectors passed to `ScopeStyle.select(...)` are emitted verbatim; treat selectors and authored CSS resource names as trusted input.

### Match sizes at reference widths

When matching a design at several widths, give `FluidRange` the widths once.
Call `scale` with one value per width for each property. At a 30rem container
width the headline below is 2rem and each side has 1.5rem of padding.
Halfway from 30rem to 50rem the headline reaches 2.25rem while the padding
decreases to 1.25rem.

```java
var range = FluidRange.container(rem(20), rem(30), rem(50));
div().container(Container.unnamed(Container.Type.INLINE_SIZE))
    .child(h2("Coastal light")
        .fontSize(range.scale(rem(1.25), rem(2), rem(2.5)))
        .px(range.scale(rem(0.75), rem(1.5), rem(1))));
```

`container` measures the nearest eligible ancestor using `100cqi`. A named
container farther up the tree cannot override a nearer eligible container.
Without one, CSS uses the small viewport inline size. For a size that always
follows the dynamic viewport width, use `FluidRange.viewport` instead.

Each interval contributes a clamped linear change. Values stay at the
endpoints beyond the range. Widths must be nonnegative and strictly increasing
after CSS rounding. Use either `px` or `rem` for all widths and values. Use
`rem` to follow the reader's root font size. A range rejects `em` because the
reference widths would change with each element's font size. For arbitrary
expressions or tokens, `CssLength.fluid` accepts the three arguments of a CSS
`clamp()` directly.

### Derive a text style

Start with `Typography.empty()` to inherit the surrounding font, or choose a family.
Keep the result of each call. For example, both headings below share a variable font,
but the smaller heading uses a fixed size:

```java
var display = Typography.of(Tokens.FONT_BODY)
    .weight(680).stretch(114)
    .size(fluid(rem(2), cqi(7.5), rem(6)))
    .lineHeight(1.05).tracking(em(-0.025))
    .wrap(TextWrap.BALANCE)
    .axes(new OpenType.Axis("GRAD", -15))
    .opticalSizing(OpticalSizing.AUTO);
var headline = display.size(rem(2)).lineHeight(1.15);

h1("Overview").typography(display);
scope.select(":scope h2", headline);
```

A text style is a `StyleBlock`. It writes only the properties you set, and later calls
on the element can refine them.

Choose the line height by what should happen when a child changes its font size.
`lineHeight(1.5)` scales with each child's font. `lineHeight(CssLength.px(24))`
and `lineHeight(CssLength.pct(150))` pass their computed length to the child.

```java
var copy = Typography.empty()
    .lineHeight(px(24))
    .textIndent(em(1.25))
    .wordSpacing(em(-0.03));
p("A paragraph with a first-line indent").typography(copy);
p("縦書き").writingMode(WritingMode.VERTICAL_RL).inlineSize(rem(12));
table().inlineSize(pct(100)).tableLayout(TableLayout.FIXED);
```

Negative indents and word spacing are valid. Word spacing takes a length.
Indentation and line height also take percentages. The inline axis runs vertically
in `VERTICAL_RL`, `VERTICAL_LR`, `SIDEWAYS_RL` and `SIDEWAYS_LR`. Choose `HORIZONTAL_TB`
for horizontal text.

### Choose the underline color

`underline()` follows the text color, including changes on focus, hover and dark
backgrounds. For an accent underline, request that color explicitly.

```java
a("/guide/", "Guide").underline();
a("/releases/", "Releases").underline(UnderlineStyle.SOLID, Tokens.ACCENT_PRIMARY);
```

### Set variable font axes and OpenType features

Use `fontWeight` and `fontStretch` to select a face by weight and width. For a font with a
grade axis and stylistic alternates, you can also write:

```java
div()
    .opticalSizing(OpticalSizing.AUTO)
    .fontAxes(new OpenType.Axis("GRAD", -12.5))
    .fontFeatures(new OpenType.Feature("liga", 0), new OpenType.Feature("ss01", 1));
```

Each call replaces the corresponding list. Tags are case-sensitive, four printable ASCII
characters long. An explicit axis such as `"wght"` overrides its high-level property.
Choose tags and ranges supported by your font. Browsers ignore unsupported settings.

Buttons and form fields inherit the family, width, optical sizing, axes and features of the
surrounding text. To animate axes, transition `Animatable.FONT_VARIATION_SETTINGS` and list the
same tags in both states:

```java
a("/guide/", "Guide")
    .fontAxes(new OpenType.Axis("GRAD", 0))
    .transition(
        Transition.of(
            CssDuration.ms(150), Easing.ease(), Animatable.FONT_VARIATION_SETTINGS))
    .on(State.HOVER, s -> s.fontAxes(new OpenType.Axis("GRAD", 100)));
```

### Shorthand and longhand precedence

Later writes replace earlier declarations for the same property. A shorthand clears earlier longhands it covers, while a later longhand refines the shorthand:

| Calls                  | Retained declarations                                       |
| ---------------------- | ----------------------------------------------------------- |
| `pt(...).p(...)`       | `padding-inline` and `padding-block` only                   |
| `p(...).pt(...)`       | `padding-inline`, `padding-block` and `padding-block-start` |
| `rowGap(...).gap(...)` | Gap shorthand only                                          |
| `gap(...).rowGap(...)` | Gap shorthand and row gap                                   |

The same rule applies to borders, to merged `Declarations` and to shorthands written with `css(...)`, such as `css("padding", "0").pt(...)`. `whiteSpace(...)` and `textWrap(...)` both decide whether lines wrap, so call `textWrap` last to keep it. Immutable value types (`Theme`, `CssLength`, `Transition`, `Animation`, `Spring`) carry `@CheckReturnValue`, so always retain their returned values.

Tessera reserves a stable scrollbar gutter on the document root. For a full-width layout, use
`document.root(s -> s.scrollbarGutter(ScrollbarGutter.AUTO))` in `withDocumentStyles`.
Use `STABLE_BOTH_EDGES` to center content between matching gutters. Overlay scrollbars occupy no
layout space in any mode.

Use `fontInherit().fontWeight(600)` on a button to inherit the surrounding typography and then
change the weight. The `font` shorthand clears earlier font declarations, including line height.
Use `filterNone()` on a selected item to remove a filter such as `filter(CssFilter.grayscale(1))`.

## Compose backgrounds and masks

Use `bg(color)` to set the fill under an image. It writes `background-color`, so it preserves the
image and size in either call order. Use `background(Background.over(...))` to replace the stack.

Give each image its own position, size, repeat mode and box. The first layer paints on top.
For a gradient border that follows the corners, let the bottom layer show through a transparent
border. The surface above it stops at the padding box.

```java
var rim = CssImage.linearGradient(120,
    new CssImage.Stop(CssColor.srgb(0x645bff), pct(0)),
    new CssImage.Stop(CssColor.srgb(0x2ad9c2), pct(100)));
var surface = ImageLayer.of(CssImage.solid(Tokens.SURFACE_CARD));
div().rounded(rem(1))
    .border(Border.solid(px(2), CssColor.transparent()))
    .background(Background.over(Tokens.SURFACE_CARD,
        surface.box(ImageLayer.Box.PADDING_BOX),
        ImageLayer.of(rim).box(ImageLayer.Box.BORDER_BOX)))
    .shadow(Shadow.ring(px(1), Tokens.BORDER_SUBTLE));
```

`ImageLayer.of(image)` centers the image without tiling. Use `at(x, y)`, `size(width, height)`,
`cover()`, `contain()` and `repeat(...)` to derive new layers. For a dot,
use `CssImage.radialGradient` with two stops and position that layer over the track color.
`CssImage.url` takes a trusted URL. Use a root-relative path such as `/assets/tile.svg` and register
the file as a site asset. The site compiler reports
[`missing-route-or-asset`](rules.md#missing-route-or-asset) for a root-relative image that
nothing serves. It does not check other relative URLs, which the browser resolves against the
stylesheet, or URLs in authored CSS text.

A mask fades the entire box including its content. Apply it to decorative artwork and keep
interactive controls outside. Use `maskComposite` after `mask` to combine layers. Calling
`mask` again resets the operators.

```java
var fade = CssImage.linearGradient(180,
    new CssImage.Stop(CssColor.white(), pct(55)),
    new CssImage.Stop(CssColor.transparent(), pct(100)));
div().mask(ImageLayer.of(fade)).on(Media.FORCED_COLORS, s -> s.noMask());
```

## Decorate a host

`before` and `after` style generated boxes on elements, scoped selectors and component parts.
Set `content` once to create the box. Further calls refine the same rule. Put state selectors
on the host so the browser can match them before it selects the pseudo-element.

```java
link.after(s -> s.content(CssContent.decorative("↗")).opacity(0.65))
    .on(State.HOVER, h -> h.after(s -> s.opacity(1)));
```

Keep meaningful text in the DOM. Use `Layout.backdrop` for decoration behind ordinary content
and `Layout.overlay` for decoration above it. Both set the host to relative positioning and
isolate its stacking context. Each uses one generated box with empty content, absolute positioning,
zero insets, the host's corner radius and disabled pointer events. The backdrop uses stack level −1
and the overlay uses 1. For a host that must remain sticky or absolute, keep its position and use
`isolate()` and `before` or `after` directly.

Browsers generate no boxes for an image. To tint a photo, apply the overlay to an element around
it. The compiler reports [`image-generated-box`](rules.md#image-generated-box) for
decorations on the image itself.

```java
var solid = ImageLayer.of(CssImage.solid(CssColor.white()));
link.styles(Layout.overlay(s -> s.p(px(3)).backgroundImage(rim)
    .mask(solid.box(ImageLayer.Box.CONTENT_BOX), solid)
    .maskComposite(MaskComposite.EXCLUDE)));
```

## Place items by track name

Use `NamedTracks` to describe one axis of a grid. For a release report, the summary covers
the last two columns even if you change their sizes or insert a new column between them.

```java
var columns = NamedTracks.of("project", GridTrack.flexible())
    .then("build", rem(6))
    .then("test", rem(6));
div().grid().gridColumns(columns).gap(Tokens.SPACE_2)
    .children(
        div().text("Release").gridColumn(columns.track("project")),
        div().text("All checks passed").gridColumn(columns.span("build", "test")));
```

Each entry emits two CSS line names. Adjacent entries share a line, for example
`[project-end build-start]`. The same API works with `gridRows` and `gridRow`.
Names are case sensitive. Empty lists, duplicate or unknown names, reserved identifiers
and reversed spans fail during authoring. A repeated track spans the whole repeat.
For an existing stylesheet use `GridPlacement.at("start")` or
`GridPlacement.between("start", "end")`. These check syntax only.

Continue using `TrackList` for numeric grids, automatic repetition and subgrid.
`gridRows` and `gridColumns` accept either through their common type, `GridTracks`.

## Reflow grid areas

Use `GridAreas` when the relationship between rows and columns changes.
Each string represents one row. Repeat a name to span cells or use a single
dot for an empty cell. Every row must have the same number of cells and
each name must fill a rectangle.

```java
var frame = Container.named("edition", Container.Type.INLINE_SIZE);
var wide = GridAreas.of("cover story", "cover credits");
var narrow = wide.reflow("cover", "story", "credits");

div().container(frame).child(
    div().grid().gridAreas(wide).gap(Tokens.SPACE_2)
        .on(frame.below(rem(30)), s -> s.gridAreas(narrow))
        .children(
            cover.styles(wide.area("cover")),
            story.styles(wide.area("story")),
            credits.styles(wide.area("credits"))));
```

`area` checks the name and places a child on both axes using the grid lines
that CSS creates for the region. `reflow` returns a new map with the same set
of names, so the children keep their placements. Use a meaningful source
order for reading and keyboard navigation. Reflow only changes the layout.

The example lets the browser size the tracks. If you specify `gridColumns`
or `gridRows`, update those declarations too when the track counts change.
Keep explicit line names distinct from the generated `name-start` and
`name-end` lines.

### Change tracks and optional panels together

Use `ResponsiveGrid` when the shape of the grid, the sizes of its tracks
and the set of visible panels change together. Build the children once and
put the query container above the grid so both the grid and its children
measure the same ancestor.

```java
enum Edition { COMPACT, SPLIT, FULL }
var frame = Container.named("report", Container.Type.INLINE_SIZE);
var sizes = Breakpoints.of(frame, Edition.COMPACT)
    .at(px(360), Edition.SPLIT)
    .at(px(580), Edition.FULL);
var layout = ResponsiveGrid.of(sizes, mode -> switch (mode) {
  case COMPACT -> GridTemplate.of("story", "notes").omit("more");
  case SPLIT -> GridTemplate.of("story notes")
      .columns(GridTrack.flexible(), px(128)).omit("more");
  case FULL -> GridTemplate.of("story more", "notes more")
      .columns(GridTrack.flexible(), px(168))
      .rows(px(96), auto());
});

div().container(frame).child(
    div().styles(layout).gap(Tokens.SPACE_2).children(
        story.styles(layout.area("story")),
        notes.styles(layout.area("notes")),
        more.flex().styles(layout.area("more"))));
```

Each template uses the rectangle rules of `GridAreas`. The default column
size is `minmax(0px, 1fr)` and the default row size is `auto`. Explicit
sizes must match the map after expanding fixed repeats. Use a standalone
`TrackList` for auto-fit and subgrid, where the track count depends on the
browser.

Every area must appear somewhere and each mode must place or explicitly
omit it. Tessera checks this when constructing the grid. An omitted child
gets `display: none` only in the specified modes. This also removes it from
the accessibility tree, so reserve omissions for optional content. At
580px the example's related stories panel returns with its own flex
layout. The DOM and keyboard order follow the children passed to the grid.

If a child sets `display` in its own container queries, apply `layout.area`
after them. Overlapping container queries apply in the order you write them,
so a later `display` would show an omitted panel again.

Place a built-in component through the root of its scoped styles:

```java
Card.of("More stories").scopeStyles(s -> s.root(layout.area("more")));
```

## Share rules

Reuse declaration sets with `StyleBlock` across elements, conditional callbacks, scope rules, starting styles, and keyframe steps:

```java
StyleBlock card = s -> s.p(Tokens.SPACE_4).rounded(Tokens.RADIUS_XL).bg(Tokens.SURFACE_CARD);

div().styles(card).on(State.HOVER, s -> s.bg(Tokens.SURFACE_SUBTLE));
scope.select(":scope > article", card);
```

A `StyleBlock` also names a flex layout to reuse, and later calls on the element still refine it:

```java
StyleBlock row = s -> s.flex().flexWrap().itemsCenter().gap(Tokens.SPACE_4);

nav()
    .styles(row)
    .gap(Tokens.SPACE_2)
    .ariaLabel("Site navigation")
    .children(a("/").text("Home"), a("/guide/").text("Guide"));
```

For a scrolling panel inside a fixed-height column, give the column a block size and configure the inner panel with `flexGrow(1)`, `flexShrink(1)`, `minBlockSize(CssLength.zero())`, and `overflowY(Overflow.AUTO)`.

## Fit a layout to its available space

Apply a `Layout` block with `styles` to keep your own elements and reading order.
`stack(gap)` separates a column of children, `cluster(gap)` wraps a row of
content-sized items, and `center(measure)` limits the box width and centers it
without changing text alignment. Compose these on the same element or use them
in scoped rules.

```java
var gap = Tokens.SPACE_3;
var frame = Layout.sidebar(rem(12), rem(24), gap);
var steps = Layout.switcher(rem(32), gap);

div().styles(Layout.center(rem(60))).styles(Layout.stack(gap))
    .children(
        div().styles(frame).children(
            outline.styles(frame.side()), article.styles(frame.content())),
        div().styles(steps).children(
            draft.styles(steps.item()), review.styles(steps.item()), publish.styles(steps.item())));
```

The sidebar keeps a 12rem rail while the content has at least 24rem left after
the gap. Below that point each child gets its own line. The switcher puts all
items in one row at 32rem and above, then stacks them together below 32rem.
It uses CSS `round(up, …)` on the difference between the threshold and the
container width, so even a fractional shortfall switches the row.

Both patterns rely on a definite available inline size. Apply the item styles
to direct children, use border-box sizing and let the parent supply the gap.
Choose a threshold that fits the items' padding, borders and gaps. Use equal
padding and borders for equal switcher columns. If you change the sidebar gap,
build a new sidebar so the content calculation includes the new gap.

### Align text, wider figures and full-width sections

A `Layout.frame` shares one set of edges across a page or an embedded article.
The first two arguments cap the reading column and the wider column. The
third gives the minimum gutter at each side. Here the gutter grows with the
space the article receives from its parent.

```java
var gutter = FluidRange.container(rem(20), rem(60)).scale(rem(1), rem(2));
var page = Layout.frame(ch(64), rem(72), gutter);
div().container(Container.unnamed(Container.Type.INLINE_SIZE)).child(
    article().styles(page).rowGap(rem(2)).children(
        intro.styles(page.content()),
        map.styles(page.wide()),
        panorama.styles(page.span(ContentFrame.Edge.CONTENT, ContentFrame.Edge.FULL))
            .inlineSize(pct(100)),
        divider.styles(page.full()),
        section().styles(page.band()).bg(Tokens.SURFACE_SUBTLE).py(rem(2))
            .child(quote.styles(page.content()))));
```

#### Place every child

Give every direct child of a frame or band a placement. Without one, the browser
puts the child in the next free column, which is usually a gutter. Both the
compiler and browser roots reject the child with
[`frame-placement`](rules.md#frame-placement). Wrap text in an
element, because text alone cannot have a placement.

The check covers frames applied to an element with `styles`. It accepts:

- a placement on the child, including one inside a condition such as `on(...)`
- a placement on a component's root, such as
  `Card.of("Tides").scopeStyles(s -> s.root(page.content()))`
- a scope around the frame with any rule, other than one for the scope's root, that
  sets a grid column, because Tessera does not work out which children a selector matches
- a child that takes no grid cell, such as a dialog, a popover, or a hidden or
  absolutely positioned element

It does not cover a frame applied in a condition or a scope rule. It also cannot
see placements from document styles or an external stylesheet, so place those
children on the element instead.

#### Choose a placement

`content()` and `wide()` center the item.
`full()` goes to both edges of the frame, even inside a sidebar. With `span`
choose a separate edge at inline start and inline end. The panorama above
starts with the text and extends right in left-to-right writing or left in
right-to-left writing.

A placement sets the space available to an item. Text and block elements fill
it. An image shrinks to fit but keeps its own width when it is smaller, aligned
to the start. Add `inlineSize(pct(100))`, as on the panorama, to enlarge a small
image to the full placement.

A `band()` spans the full width and inherits the columns and their names via
CSS subgrid. Put the background on the band and inline padding on its children
to preserve alignment. For other grids, `subgridColumns(placement)` inherits
the tracks and names covered by any column placement.

Use a container with a definite inline size. Set `rowGap` for spacing between
rows. Avoid `gap`, which also separates the frame's five columns. The four extra
gaps push content past the edge of a narrow frame and move text inside a band
out of line with the text around it. The wide column contracts to the
reading column when space is tight or its limit is smaller. Each gutter is
clamped between zero and 25% of the frame so at least half the space remains
available on narrow screens. Use lengths or percentages that can participate
in CSS math.

## Apply conditional styles and cascade layers

Tessera orders generated rules into explicit CSS cascade layers so overrides stay predictable without specificity escalation:

```mermaid
flowchart LR
    accTitle: CSS cascade layer order
    accDescr: Cascade layers apply from lowest precedence on the left to highest precedence on the right: reset, base, theme, components, utilities.
    reset --> base --> theme --> components --> utilities
```

An element's style compiles to one rule in `utilities`, so it overrides every `ScopeStyle` rule in `components`. Conditional styles nest inside the rule they are written on.

Call `on(condition, styles)` to apply declarations while a `Condition` holds. Conditions can nest, and a condition that already holds adds nothing when nested again: `on(State.HOVER, s -> s.on(State.HOVER, ...))` writes into the one hover rule, and `ScopeStyle.on(query, ...)` inside a block for an equal query joins that block. A conditional rule that ends up empty is not emitted.

| Condition, in emission order | Matches |
| --- | --- |
| Container query | Size, stuck-edge, or snapped-axis conditions on a `Container` handle, in call order. |
| `State` | An element state, in fixed order: `HOVER`, `FOCUS_WITHIN`, `FOCUS_VISIBLE`, `ACTIVE`, `CHECKED`, `OPEN`, `POPOVER_OPEN`, `SELECTED`, `CURRENT`, `TARGET`, `PRESSED`, `EXPANDED`, `BUSY`, `USER_INVALID`, `USER_VALID`, `DISABLED`. |
| `Group` state | An enclosing element marked with the `Group` in that state, in the same state order. |
| `Media` | `MOTION_SAFE` (`prefers-reduced-motion: no-preference`), then `FORCED_COLORS`, then `PRINT`. |

Because state order is fixed regardless of call order, `ACTIVE` always beats `HOVER`, and `DISABLED` beats all other states. This includes both native disabled controls and elements with `aria-disabled="true"`. Guard the event handlers of ARIA controls. Hover and active rules exclude disabled elements with a zero-specificity guard. A state adds the specificity of its pseudo-class, so state styles stay active across container breakpoints. Container queries that hold at the same time apply in the order you write them, so write `atLeast` queries from narrow to wide. Repeating a query after a different one starts a new rule at that point. `ScopeStyle.on(query, rules)` wraps multiple rules in one media or container query.

Use `on(State.anyOf(State.HOVER, State.FOCUS_VISIBLE), s -> s.underline())` for a shared pointer and keyboard treatment. Alternatives share one rule regardless of order or duplicates. Its rank follows the last supplied state in the table. Ties retain first-use order. Nest two `on` calls to require both states.

`USER_INVALID` and `USER_VALID` follow the browser's `:user-invalid` and `:user-valid` states
until an application supplies `aria-invalid`, for example through `Field.validation`.
With explicit validity, `true` shows an error and `false` clears it. Browser success styling
stays off so a syntactically valid value cannot contradict an application error.

`SELECTED`, `PRESSED`, `EXPANDED` and `BUSY` match the corresponding ARIA attribute set to `true`. `CURRENT` matches a nonempty `aria-current` other than `false`. These rules follow existing semantics and never set an attribute. Use `CHECKED` for native checkboxes and `POPOVER_OPEN` for open popovers.

Mark an element with a `Group` to style its descendants by its state. A group state adds no specificity, so a descendant's own states still override its group states:

```java
var row = Group.named("row");
li()
    .group(row)
    .child(button()
        .opacity(0)
        .on(row.anyOf(State.HOVER, State.FOCUS_WITHIN), s -> s.opacity(1))
        .text("Rename"));
```

`row.anyOf(...)` combines states in one selector. Reordering or repeating states reuses the same rule, ranked by its last state in declaration order. Use the same condition on several descendants to coordinate their response.

`group(row)` adds the class `g-row`, and `row.state(State.HOVER)` emits `:where(.g-row:hover:not(:where(:disabled,[aria-disabled="true" i]))) &`, so it works the same in static pages and live roots. A descendant matches while *any* enclosing element marked with the group is in the state, not only the nearest, so give nested groups distinct names. To style an element by the state of its descendants instead, use a `:has()` selector in a `ScopeStyle` rule.

Use `startingStyle(...)` to define entry-transition starting values:

```java
scope.select(":scope:open", s -> s.opacity(1).startingStyle(start -> start.opacity(0)));
```

Declare a container once and query it through its handle:

```java
var cards = Container.named("cards", Container.Type.INLINE_SIZE);
div()
    .container(cards)
    .child(article().on(cards.atLeast(rem(30)), s -> s.flexRow()));
```

Size queries support `atLeast(length)`, `below(length)` and `between(minimum, limit)` (inclusive minimum, exclusive limit). A `SCROLL_STATE` container supports `stuck(edge)` and `snapped(axis)`. An unnamed handle targets the nearest ancestor container of the matching type; `containerNone()` clears a container declaration.

### Share breakpoints across a component

Give each layout a name when several parts change together. Declare the container on an ancestor of the elements that use the queries.

```java
enum View { STACKED, SIDE, FULL }
var frame = Container.named("guide", Container.Type.INLINE_SIZE);
var sizes = Breakpoints.of(frame, View.STACKED)
    .at(rem(36), View.SIDE)
    .at(rem(60), View.FULL);

div().container(frame).child(
    div().grid()
        .responsive(sizes, (mode, s) -> s.gridColumns(TrackList.equal(switch (mode) {
          case STACKED -> 1;
          case SIDE -> 2;
          case FULL -> 3;
        })))
        .children(title, summary, details.on(sizes.below(View.SIDE), s -> s.hidden())));
```

Tessera calls the callback once per registered mode when building styles. The browser selects one range using native container queries. At exactly 36rem the middle range begins, and at 60rem it ends. The middle condition is a single `@container guide (36rem <= inline-size < 60rem)`. No JavaScript runs on resize. Put shared styles outside the callback so they also apply without a matching ancestor.

The same `responsive` callback is available on scopes and typed component styles. Use `sizes.only(View.SIDE)`, `sizes.atLeast(View.SIDE)` or `sizes.below(View.FULL)` with `on` for individual changes. Changes written after `responsive` override it wherever both apply.

```java
Callout.of(Callout.Kind.NOTE, "Details")
    .scopeStyles(scope -> scope.responsive(sizes, (mode, view) ->
        view.part(Callout.ICON, s ->
            s.inlineSize(mode == View.FULL ? px(28) : px(20)))));
```

When the modes already select reusable blocks, pass the selector directly. A recipe can use
your own enum or the built-in `Size`. The same form works for a component recipe in
`scopeStyles(s -> s.responsive(widths, tabs::forSize))` and for functions returning a `ScopeBlock`
inside document styles.

```java
var widths = Breakpoints.of(frame, Size.SM).at(rem(36), Size.LG);
var labels = StyleRecipe.element(Variant.SOLID, Size.SM, s -> s.fontWeight(600))
    .size(Size.SM, s -> s.fontSize(rem(0.75)))
    .size(Size.LG, s -> s.fontSize(rem(1.25)));
div().container(frame).child(Badge.of("Published").responsive(widths, labels::forSize));
```

Run `tessera examples check responsive` to compile and render the [full example](../examples/static/example/Responsive.java).

Each `at` returns a new set of breakpoints. Use unique modes and increasing positive lengths in a single unit (`px`, `em` or `rem`). Values must still differ after CSS rounding. For independent conditions with mixed units or calculations, use the container handle directly.

## Add transitions and animations

`Transition.controlFeedback()`, `Transition.overlayEntry()`, and `Transition.disclosure()` provide coordinated duration, easing, and property sets. For spatial movement, build the transition with `whenMotionSafe()` (or write it inside `on(Media.MOTION_SAFE, ...)`) and keep the resting visible state outside the condition. Because a condition that already holds adds nothing, a motion-safe transition written inside `on(Media.MOTION_SAFE, ...)` joins that rule rather than nesting a second `@media` block.

### Use CSS beyond the typed API

For a property or value that the typed setters cannot express, pass one declaration to
`css`. For complete rules, call `stylesheet` on a `ScopeStyle` in `configureScope` or a built-in component’s `scopeStyles` callback.

```java
scope.select(":scope h1", s -> s.css("text-box-trim", "trim-both")
    .css("text-box-edge", "cap alphabetic"));
scope.stylesheet("""
    @supports (mask-mode: alpha) {
      :scope .art { mask-mode: alpha }
    }
    """);
```

**Use only trusted author code.** Never interpolate request data, Markdown or user input.
The structural checks catch common mistakes such as unbalanced braces. They do not
sanitize CSS, validate property grammars or limit URLs.

- Pass a plain property name and a single value without a final semicolon or `!important`.
  Use `customProperty` for custom properties. Known properties share the typed setters'
  slots and shorthand handling. Other properties follow them in the order you last wrote them. Tessera
  cannot infer the longhands of unknown shorthands.
- `stylesheet` appends rules verbatim after typed selectors and before grouped queries.
  A call inside `scope.on` stays inside that query. Text and whitespace affect scope reuse.
  The surrounding layer and scope still apply. In document styles the rules are global.

### Coordinate properties

Pass transitions in one call to keep separate durations, delays, and easings for each property.

```java
var ink = Transition.of(CssDuration.ms(120), Easing.ease(), Animatable.COLOR);
var shift = Transition.spring(Spring.SNAPPY, Animatable.TRANSLATE).delay(CssDuration.ms(40));
label.transition(ink, shift)
    .on(row.anyOf(State.HOVER, State.FOCUS_WITHIN),
        s -> s.textColor(Tokens.ACCENT_TEXT).translate(Translation.x(rem(0.375))));
```

Here the label changes color immediately and starts moving 40 ms later. With reduced motion the position changes at once and the color still fades. Use each property once per call. Separate calls can supply a fallback for the same property under a different motion preference.

If reduced motion turns on mid-transition, the plain property list excludes the moving
properties. A motion-only list uses a local `transition-property: none` fallback. Simply dropping
the media rule would restore `all` and could leave movement running. In a live view, handle
[completion and cancellation](browser-rendering.md#complete-a-motion-once) together.

Each transition sets its own delay, so a state can drop the delay of the resting style. This panel waits 200 ms before it fades out and appears at once on hover:

```java
var fade = Transition.of(CssDuration.ms(150), Easing.ease(), Animatable.OPACITY);
panel.opacity(0).transition(fade.delay(CssDuration.ms(200)))
    .on(row.state(State.HOVER), s -> s.opacity(1).transition(fade));
```

### Use spring transitions

A `Spring` describes motion by feel: a perceptual duration and a bounce from `-0.5` to `0.7`. Tessera solves the spring in closed form and compiles it to a CSS `linear()` easing, so the browser plays the motion natively without script.

```java
var lift = Transition.spring(Spring.SNAPPY, Animatable.TRANSLATE);

div()
    .transition(Transition.of(CssDuration.ms(150), Easing.ease(), Animatable.OPACITY))
    .transition(lift)
    .on(State.HOVER, s -> s.translate(Translation.y(rem(-0.75))));
```

| Bounce | Motion | Presets (500ms) |
| --- | --- | --- |
| `0` | Fastest arrival without overshoot | `Spring.SMOOTH` |
| `0` to `0.7` | Overshoots, then settles in shrinking oscillations | `Spring.SNAPPY` (`0.15`), `Spring.BOUNCY` (`0.3`) |
| `-0.5` to `0` | Approaches more slowly, never overshooting | `Spring.of(duration, -0.5)` |

`Transition.spring(...)` runs over the spring's `settlingDuration()`, the whole milliseconds until it stays within 0.1% of its end value, so it lasts longer than the perceptual duration. The transition is always motion-safe: with reduced motion the properties change at once, or follow a plain transition written on the same style, such as the opacity fade above. A bouncy spring overshoots, so it suits position, size, and transforms; opacity and colors clamp at the ends of their range.

The compiled curve stays within 0.002 of the exact spring and is computed with `StrictMath`, so static pages and browser roots emit byte-identical CSS. A typical spring compiles to about 20 stops. Bounces further from `0` settle more slowly and compile to longer curves; the bounce range keeps every spring settling within about four times its perceptual duration and under 600 characters of CSS. Each `Spring` compiles once, the first time its `easing()` or `settlingDuration()` is read, so presets you never use cost nothing; keep springs in constants rather than creating them on every render.

To emit a spring's curve once in `@layer theme` instead of in every rule that uses it, store its easing and duration in tokens and register them in the theme:

```java
var settle = Spring.of(Duration.ofMillis(450), 0.2);
var easeSettle = new DesignToken.Easing("ease-settle", settle.easing());
var settleDuration = new DesignToken.Duration("settle-duration", settle.settlingDuration());
var theme =
    Theme.defaults()
        .with(easeSettle, settle.easing())
        .with(settleDuration, settle.settlingDuration());

var slide = Transition.of(settleDuration, easeSettle, Animatable.TRANSLATE).whenMotionSafe();
```

Pass a spring's `settlingDuration()` and `easing()` to `Animation.of(...)` to play keyframes along it.

### Play keyframe animations

`Animation` registers its `Keyframes` automatically and runs only when the user does not prefer reduced motion:

```java
var pulse =
    Keyframes.named("pulse")
        .start(s -> s.opacity(1))
        .at(50, s -> s.opacity(0.5))
        .end(s -> s.opacity(1));

div().animation(Animation.of(pulse, CssDuration.ms(800), Easing.ease()));
div().animation(Animation.enterViewport(Keyframes.FADE_UP));
```

Use `visibility(Visibility.HIDDEN)` to hide a control while preserving its space. A hidden control leaves keyboard navigation and the accessibility tree. Use `hidden()` when the box should leave the layout too.

For discrete frames such as clock digits, `Easing.steps(1)` holds each keyframe until the next offset. `Easing.steps(n)` divides each interval into `n` equal steps. Use a positive count.

Use `then` for consecutive steps and a single `animation` call for parallel tracks.

```java
var lift = Keyframes.named("lift").start(s -> s.translate(Translation.y(zero())))
    .end(s -> s.translate(Translation.y(rem(-1))));
var land = lift.reversed("land");
var jump = Animation.of(lift, CssDuration.ms(300), Easing.easeOut())
    .then(Animation.of(land, CssDuration.ms(500), Easing.easeIn()));
button().on(State.HOVER,
    s -> s.animation(jump, Animation.of(pulse, CssDuration.ms(800), Easing.linear())));
```

Each step starts after the previous duration plus any explicit `delay(CssDuration)`. CSS computes the offsets so theme tokens still work. Apply `staggerBySiblingIndex` after chaining to shift the entire sequence. Scroll-driven animations follow progress, so they reject both `delay` and `staggerBySiblingIndex`. Both operands of `then` must be finite timed animations. Use `repeat(count)` to repeat each step. `infinite()` loops a single animation and rejects sequences. Scroll timelines and reveals can run alongside a sequence.

Timed steps release their properties when they finish. Use `fill(Animation.Fill.FORWARDS)` to hold an endpoint across a gap. If two steps affect the same property, the later active step wins, including during a backwards fill. A second `animation(...)` call replaces the entire list.

| Effect | API |
| --- | --- |
| Animate through viewport entry or exit | `Animation.enterViewport(...)`, `Animation.leaveViewport(...)` |
| Reveal once with sibling stagger | `Animation.revealOnce(...).staggerBySiblingIndex(60)` |
| Track page scroll progress | `Animation.scrollProgress(...)` |
| Track the element's own scroll position | `Animation.ownScroll(...)` |
| Animate the middle half of a panel | `Animation.nearestScroll(progress).range(25, 75).fill(Animation.Fill.BOTH)` |
| Finish a reveal early | `Animation.viewProgress(Keyframes.FADE_IN, Animation.ViewPhase.ENTRY, 0, 70)` |
| Follow the inline scroll axis | `.along(TimelineAxis.INLINE)` |
| Built-in keyframe presets | `Keyframes.FADE_IN`, `FADE_UP`, `SCALE_IN`, `SLIDE_INLINE`, `FADE_OUT` |

Use a named timeline when a sibling of the scroller needs the same progress. Apply the scope
to each copy of the scene so another copy can safely reuse the name.

```java
var log = ScrollTimeline.named("log");
var scene = div(
    scroller.scrollTimeline(log, TimelineAxis.INLINE),
    indicator.animation(Animation.scrollProgress(progress, log)
        .range(10, 90).fill(Animation.Fill.BOTH)))
    .timelineScope(log);
```

The source sets the axis. A consumer cannot change it with `along`. Keep one source per name
inside the scope. With no scrollable overflow or reduced motion the indicator rests in its
ordinary style. Keep essential labels outside the animation.

A scroll range measures the available scroll distance of the root, element itself, nearest scrolling ancestor or named source. A view range measures progress through one phase of the animated element's passage through its scrollport. Use `COVER` for the entire passage, `CONTAIN` while one box fits inside the other, or `ENTRY_CROSSING` and `EXIT_CROSSING` for passage across a single edge. Both bounds must increase within 0–100 after rounding to three decimal places.

`viewProgress` holds both endpoints by default. For scroll ranges, set `fill` explicitly if the resting style differs from the endpoints. Keep essential information in the resting style so it remains available with reduced motion.

For values that change on every frame in a browser root, use [`live(...)`](browser-rendering.md#animate-values-without-new-rules) so CSS rules stay bounded. Check engine availability for scroll-state and scroll-triggered features in [Browser support](browser-support.md#platform-features).

### Time shared elements across routes

Attach the same `TransitionKey` to a counterpart on each page. Use document styles to set the native morph's duration and easing, or to replace the animation of either snapshot.

```java
var hero = TransitionKey.of("docs-hero", "hero-morph");
var fade = Animation.of(Keyframes.FADE_IN, CssDuration.ms(280), Easing.easeOut());
var compiler = Compiler.forSite().withDocumentStyles(document -> document
    .styles(ViewTransition.forKey(hero)
        .timing(CssDuration.ms(420), Easing.easeInOut())
        .incoming(fade))
    .styles(ViewTransition.root().timing(CssDuration.ms(180), Easing.ease())));
```

Here the old image fades over 420 ms while the browser interpolates the shared element's position and size. The new image finishes fading in at 280 ms. The remaining page fades over 180 ms. Use `outgoing` to replace the old snapshot's fade as well. Snapshot animations accept timed steps and sequences. They cannot wait on scroll or depend on a sibling index. A snapshot has no resting style, so it holds the first frame before its animation starts and the last frame until the transition ends.

`during("color-scheme")` limits a rule to a transition type. For a diagonal wipe, use `backdrop(color)` on the root to paint the gap between the clipping paths of the two snapshots. The native fades add the colors of both snapshots together (`plus-lighter`); `mixBlendMode(mode)` replaces that blending. Timing, paint and snapshot rules honor reduced motion. Browsers without cross-document view transitions use ordinary navigation. The compiler still checks shared keys for duplicates and missing counterparts. The snapshots belong to the document, so a `ViewTransition` in a component's scope throws `IllegalStateException`.

## Skip rendering far-off content

Long documents, lists, and tables can let the browser skip layout and paint for content far from the viewport. Call `contentVisibilityAuto(intrinsicBlockSize)` on each block-level section:

```java
li().contentVisibilityAuto(rem(3)).children(title, summary);
```

It emits `content-visibility: auto` with `contain-intrinsic-block-size: auto <length>`. Until a section first renders it reserves the estimated block size, and afterwards the browser remembers the size it last rendered at, so the scrollbar stays steady. Skipped content stays in the accessibility tree, the tab order, and find-in-page, and renders as soon as it is focused, found, or scrolled near.

The section contains its layout, style, and paint: it clips overflowing content such as shadows, and it becomes the containing block of positioned descendants. Its inline size comes from its container, so apply it to sections stacked in the block direction rather than to shrink-to-fit items.
