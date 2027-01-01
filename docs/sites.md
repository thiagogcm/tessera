# Sites

Compile routes and static assets together into a validated, publishable site. The [Getting started](getting-started.md) guide walks through a minimal application; this guide covers routing, output modes, assets, link validation, navigation, search, and hosting.

## Define routes

`SiteDefinition` requires at least one `SiteRoute`. Each route has a path, a title and a body:

```java
var site =
    SiteDefinition.of(
            SiteRoute.of("/", "Home", main(h1("Home")))
                .withDocumentTitle("Tessera, a static site compiler"),
            SiteRoute.of("/guide", "Installation guide", main(h1("Guide")))
                .withDescription("How to set up Tessera")
                .withLabel("Install")
                .withGroup("Guides"))
        .withTitleSuffix(" | Tessera");

var compiled = Compiler.forSite().compile(site);
SiteWriter.writeToDirectory(compiled, Path.of("target/site"));
```

The title is also the label of the page in navigation and search. Each `with...` call returns a changed copy:

| Call | Changes |
| --- | --- |
| `SiteRoute.withDescription(String)` | `<meta name="description">`, the entry in `search-index.json`, and the item in `SiteNavigation.searchPalette` |
| `SiteRoute.withLabel(String)` | The text of navigation links to the page |
| `SiteRoute.withGroup(String)` | The navigation group and the search category |
| `SiteRoute.withDocumentTitle(String)` | The whole `<title>`, without the suffix of the site |
| `SiteDefinition.withTitleSuffix(String)` | The end of the `<title>` of every other page. Labels stay as they are |

### Share a layout

Set what every page shows around its body with `withLayout`. The layout receives the page and all the pages of the site:

```java
static Content layout(SiteRoute page, List<SiteRoute> pages) {
  var menu = nav().ariaLabel("Pages");
  for (var other : pages) {
    menu.child(
        a(other.path(), other.navigation().label())
            .onlyIf(other == page, link -> link.ariaCurrent(AriaCurrent.PAGE)));
  }
  return fragment(menu, page.document().body());
}

SiteDefinition.of(routes).withLayout(Docs::layout);
```

- `SiteRoute.path()` is the path to link to, such as `/guide/`.
- `page.document().title()` is the title without the suffix, for example for the `<h1>`.
- To give some pages another frame, return it for their path or group.
- The compiler lays out pages concurrently, so keep no state between calls.

### Set the language, search engine and search details

Use a `PageDocument` for a page in another language or with settings for search engines:

| Call | Emits |
| --- | --- |
| `PageDocument.withLang(Locale)` | `<html lang>` with the BCP 47 language tag. The default is `Locale.ENGLISH` |
| `PageDocument.withSeo(SeoMetadata)` | Canonical URL, robots directives, and sitemap settings |

Set navigation and search independently when several projects share a heading:

```java
var seo = SeoMetadata.defaults().withLastModified(LocalDate.of(2026, 1, 5));
var document = PageDocument.of("Architecture | Tessera", body).withSeo(seo);
var route = SiteRoute.of("/tessera/architecture", document)
    .withNavigation(NavigationMetadata.of("Architecture").withGroup("tessera"))
    .withSearch(SearchMetadata.of("Architecture (Tessera)").withCategory("Docs")
        .withDescription("How Tessera compiles a site"));
```

The pager skips `.withHidden()` routes and stays in the current group. A hidden page has no pager links. Search `.withExcluded()` removes a page and its headings from the index and fallback palette. An optional `category` groups fallback links and matches with the keyword weight in indexed search. Search descriptions default to the document description.

`SeoMetadata.defaults().withCanonicalUrl(uri)` overrides the canonical link with an absolute HTTP(S) URL. The sitemap lists only routes whose canonical URL is their published URL. `.withNoIndex()` also removes a page from the sitemap, `.withNoFollow()` controls link crawling, and `.withoutSitemap()` omits a page without changing robots directives. `.withLastModified(date)` supplies `<lastmod>`. Add link previews with the [`SocialMeta`](documents.md#add-link-preview-tags) component. These settings leave site search and navigation unchanged.

### Know the paths of a page

| Logical route | Link path (`SiteRoute.path()`)        | Generated file     |
| ------------- | ------------------------------------- | ------------------ |
| `/`           | `/`                                   | `index.html`       |
| `/guide`      | `/guide/`                             | `guide/index.html` |
| `/about.html` | `/about.html`                         | `about.html`       |

`site.route("/guide")` returns `Optional<SiteRoute>` using the same path normalization as route construction.

Create a `SiteDefinition` with `SiteDefinition.of(routes)`. Each `with...` call returns a new site:

- `withAssets(Asset...)`: Static files published alongside pages.
- `withFonts(FontFace...)`: Self-hosted font faces (see [Self-host fonts](#self-host-fonts)).
- `withIcon(Asset)`: The image browsers show for the site in tabs and bookmarks. It is published like an asset, and every page links it. One SVG serves every size.
- `withBaseUrl(URI.create("https://example.com"))`: The URL the site is published at. Generates `sitemap.xml` and gives each page a `<link rel="canonical">` to its absolute URL, such as `https://example.com/guide/`. Omit it to skip both. The URL can have a path, for a site that [shares its origin](#publish-under-a-path).
- `withHeaders(SequencedMap<String, String>)`: Response headers for every page and file; defaults to `SiteDefinition.DEFAULT_HEADERS`.
- `withLinkSpeculation(LinkSpeculation)`: Defaults to `PRERENDER`. Pages with a browser-bundle deployment policy publish rules via a `Speculation-Rules` response header; other pages embed them in `<head>`. The rules leave out [dynamic routes](#combine-static-pages-with-a-backend) and redirects that lead to them.

Pass individual assets, font faces and search keywords directly, or pass a list when the values come from data. Each call replaces that setting. For example, `site.withFonts()` clears all font faces on the returned copy. Dynamic routes accept individual paths or a collection.

### Publish under a path

A GitHub Pages project site shares the origin of its owner and lives under a path. Put that path in the base URL and keep writing every route, asset, link and redirect from the root of your site:

```java
var site =
    SiteDefinition.of(
            SiteRoute.of("/", "Home", main(a("/guide/", "Guide"))),
            SiteRoute.of("/guide", "Guide", main(h1("Guide"))))
        .withBaseUrl(URI.create("https://user.github.io/project"));
```

The compiler publishes the link as `/project/guide/`. It adds the path to URLs in attributes, typed CSS images, fonts, script modules, workers, browser bundles, search results, speculation rules and redirect targets. To move the site to its own domain, change the base URL. Path segments use letters, digits and `_~.-`. A link that already includes the path reports `missing-route-or-asset`.

- URLs in the attributes of [raw HTML](documents.md#placement-order-and-trust-boundaries) follow the same rule.
- CSS text passed to `stylesheet(...)`, script sources and the contents of assets are published as written. Use relative URLs there. A script can also read `document.documentElement.dataset.basePath`, which is absent without a path.
- [Live views](browser-rendering.md) write links and call `fetchText("/greeting.txt", ...)` from the site root too.
- Files are written without the path. Upload the contents of `target/site` as the project's site. GitHub Pages reads neither `_headers` nor `_redirects`.
- The preview answers under the same path, such as `http://localhost:8080/project/`, so a URL that misses it fails there as it does on the host.

Configure themes and output modes on the immutable [`Compiler`](#choose-an-output-mode) value (`Compiler.forSite().withTheme(theme).withOutputMode(mode)`).

## Choose an output mode

`Compiler.forPage()` defaults to `OutputMode.inline()`. `Compiler.forSite()` defaults to `OutputMode.external("/assets")` so every route shares one content-hashed stylesheet. `OutputMode` is a sealed interface (`OutputMode.Inline` or `OutputMode.External`).

| Mode | Stylesheet | Page scripts | Publication contract |
| --- | --- | --- | --- |
| `OutputMode.inline()` | Embedded `<style>` | Embedded `<script type="module">` | Standalone pages only; `assets()` is always empty |
| `OutputMode.external("/assets")` | `/assets/styles/main-<hash>.css` | `/assets/scripts/<sanitized-id>-<hash>.js` | Publish every returned asset at its path |

Compile a standalone page with external assets:

```java
var page = Compiler.forPage().withOutputMode(OutputMode.external("/assets")).compile(document);
```

Under external output, vendored modules that page scripts import are published as `<assetBase>/modules/<sanitized-name>-<hash>/<entry>`, dedicated workers under `<assetBase>/workers/`, and [browser bundles](browser-rendering.md#publish-a-browser-bundle) under `<assetBase>/wasm/`; see [Import a vendored module](documents.md#import-a-vendored-module).

Asset base paths must be absolute URL paths of ASCII letters, digits, `.`, `_` and `-`; relative paths, `//`, and `..` are rejected. Because filenames include content hashes, changing a resource produces a new URL.

### Split large sites by route

Share one sheet for sites whose visitors move between many similar pages. If visitors typically open just one page, try the route policy used by the [showcase](../tessera-showcase/src/main/java/dev/nthings/tessera/showcase/ShowcaseSite.java).

```java
var compiler = Compiler.forSite()
    .withOutputMode(OutputMode.external("/assets", OutputMode.Stylesheets.ROUTE));
var site = compiler.compile(definition);
for (var url : site.page("/guide/").stylesheets()) {
  System.out.println(url + " " + site.assets().get(url).byteLength());
}
```

Every page loads a common stylesheet followed by at most one additional file. Identical files share a content hash. A page with no extra rules makes no extra request. Font faces, document styles, the layer order, theme, keyframes, property registrations and transitions stay global.

The compiler keeps the common prefix of each component and utility layer. Once routes diverge, it emits the remaining rules in the original site order, including a repeated rule if moving it earlier could change the cascade. A component with verbatim stylesheet blocks may define names used outside the component, so its rules reach every page. Use typed styles or scoped selectors for route-local styling.

Compare the total compressed bytes on the first visit and the additional files on typical subsequent visits. `tessera --json inspect` reports the generated links in `data.stylesheets`. The default `OutputMode.Stylesheets.SHARED` emits one file for the whole site. Standalone pages always have one generated stylesheet.

### Allow the page transition rule

Under external output, each page also holds the rule that animates navigation between pages in a small `<style>`, before the stylesheet link. Chromium can cancel the animation when the stylesheet arrives late and the rule exists only there.

If you set a `Content-Security-Policy` that restricts `style-src`, add this source:

```text
'sha256-Gf7GwWFMdNGCTu6tqOt5jY3AwXItYXg3NVhcuQZ77QY='
```

Without it, the browser blocks the `<style>` and reports a policy violation. The page still works, and the copy of the rule in the stylesheet still animates navigation when the stylesheet arrives in time. Pages with a browser bundle allow the rule in their own policy, unless [yours replaces it](#replace-the-policy-of-browser-bundle-pages).

### Hold everything in one document

With `OutputMode.inline()` one HTML document holds every file Tessera generates: the stylesheet, page scripts, vendored modules, and browser bundles. Use it for a page that travels as a single file, such as the content of a sandboxed frame. URLs you write, such as an image `src`, stay as written. To hold your own files too, [write them as data URLs](#hold-images-and-fonts).

- Compiling a `SiteDefinition` with this mode throws `IllegalStateException`: the pages of a site share their files, so a site needs `OutputMode.external(assetBase)`.
- When the page runs code, `headers()` holds the policy it needs: `script-src 'unsafe-inline' 'wasm-unsafe-eval' data: blob:`, with `data:` and `blob:` also allowed for images and connections. A host that embeds the HTML another way must allow the same sources.
- That policy protects less against script injection than the one of external output, so serve the page isolated from your other pages.

#### Hold images and fonts

`asset.dataUrl()` gives the content of a file as a URL. Pass it where you would write `asset.url()`:

```java
var paper = Asset.file("/paper.webp", Path.of("assets/paper.webp"));
var inter = Asset.file("/inter.woff2", Path.of("assets/inter.woff2"));
var texture = new DesignToken.Image("texture", CssImage.none());

var page =
    Compiler.forPage()
        .withTheme(Theme.defaults().with(texture, CssImage.url(paper.dataUrl())))
        .compile(PageDocument.of("Report", main(
            header(h1("Report")).backgroundImage(texture),
            footer(p("End")).backgroundImage(texture))),
            FontFace.of("Inter", inter).withWeight(100, 900));
```

- The compiler embeds each standalone font source in inline output. External output publishes the files and honors font preloads. Use `SiteDefinition.withFonts` for a site.
- A data URL takes about a third more bytes than its file, and each place that writes it holds a copy. Store an image that several styles use in a `DesignToken.Image`, as above. The page then holds it once, in a custom property.
- `sizes().embedded()` counts these bytes in the `stylesheet` entry. Compare them with `asset.byteLength()`.
- Under external output, register the file and use `asset.url()`, so that the browser can cache it.

### Understand compiled outputs

Compilation returns immutable data structures and performs no output I/O.

```mermaid
erDiagram
    accTitle: Site inputs and compiled artifacts
    accDescr: SiteDefinition combines routes and assets into CompiledSite, which produces HTML pages, shared CSS, generated files, and per-route response headers.
    SITE_DEFINITION ||--|{ SITE_ROUTE : declares
    SITE_DEFINITION ||--o{ ASSET : registers
    SITE_ROUTE ||--|| PAGE_DOCUMENT : wraps
    SITE_DEFINITION ||--|| COMPILED_SITE : "Compiler.forSite().compile()"
    COMPILED_SITE ||--|{ HTML_PAGE : "pages() in route order"
    COMPILED_SITE ||--|{ PUBLISHED_FILE : "assets(): files, CSS, JS, wasm, search-index.json, sitemap.xml"
    HTML_PAGE ||--o{ PAGE_HEADERS : "headers()"
```

| Result type | Accessors |
| --- | --- |
| `CompiledPage` | `html()`, `css()`, `assets()`, `headers()`, `bundles()`, `workers()`, `embedded()`, `warnings()`, `sizes()` |
| `CompiledSite` | `pages()` in route order, `page(route)`, `css(route)`, `assets()`, `siteHeaders()`, `redirects()`, `siteWarnings()`, `warnings()`, `headersFile()`, `searchIndexJson()`, `sitemapXml()`, `sizes()` |
| `CompiledSite.Route` | `html()`, `stylesheets()`, `headers()`, `bundles()`, `workers()`, `embedded()`, `warnings()` |

`site.page("/guide/")` looks up the normalized route. Its `stylesheets()` lists the generated paths in link order. Read individual files from `site.assets()` or call `site.css("/guide/")` to decode and join them. Route lookup leaves the stylesheets encoded. `site.warnings()` combines route and site diagnostics in publication order.

## Measure published bytes

Call `sizes()` on a compiled page or site for a [size report](../examples/static/example/Sizes.java) of that exact output.

```java
var publication = Compiler.forSite().compile(site);
SiteWriter.writeToDirectory(publication, Path.of("target/site"));
var sizes = publication.sizes();
System.out.printf("%d HTML + %d external = %d bytes%n",
    sizes.htmlBytes(), sizes.externalBytes(), sizes.totalBytes());
sizes.files().stream().limit(5)
    .forEach(file -> System.out.println(file.bytes() + "  " + file.path()));
```

`files()` lists every emitted path, largest first. A shared font counts once. Identical bytes at two paths count twice. The total includes lazy images, the search index and deployment files such as `_headers`, `_redirects` and `sitemap.xml` when present. The writer’s `.tessera-site` marker and files retained from earlier builds are outside the report.

The HTML of a standalone document has no assigned path. In inline mode its UTF-8 length is the entire publication. `sizes.embedded()` lists payloads already counted inside that HTML. Each entry compares the emitted bytes with `sourceBytes()` before escaping or compression and Base64 encoding. A generated import map includes its module URLs. Raw HTML stays opaque.

`sizes.bundles()` groups [Web Image activations](browser-rendering.md#choose-when-the-application-starts) by page and bundle. The bootstrap runs at page load. If any host starts on `LOAD`, all hosts of that bundle start then. Otherwise the first applicable `VISIBLE` or `PRESS` event starts them. `publication.bundles()` gives the same list. Each entry maps stable resource IDs to output paths. For example, `search.image` resolves to the hashed Wasm file for that build.

Declare files fetched by the application on activation with the entry. Tessera publishes them at their original paths and checks collisions. The application decides when to fetch them.

```java
var search = GraalWebImage.read(Path.of("target/search.twi"))
    .withDependency("index", Asset.of("/search/index.bin", index));
var label = "Start search (" + search.activationBytes() + " bytes)";
```

`activationBytes()` sums the launcher, image and declared dependencies before HTTP compression. It excludes the shared bootstrap. The manifest reports zero external activation bytes for embedded output, which cannot publish separate dependencies. A shared index can appear under several entries. Use the file list for site totals and browser observations for actual requests.

`sizes.workers()` lists the files behind each [dedicated worker](documents.md#dedicated-module-workers) of a page. A resource ID joins the name of the worker and the path of the file in its module, as in `sum:lib/add.wasm`. It stays the same when an edit changes the hashed output path. `bytes()` adds up the files, which `files()` already counts. Inline output lists no worker here, because `embedded()` holds it under its name.

## Register assets and images

Register static files with absolute logical paths so site validation recognizes them as valid link and media destinations:

```java
var withAssets =
    site.withAssets(
        Asset.file("/assets/logo.svg", Path.of("assets/logo.svg")),
        Asset.text("/assets/robots.txt", "User-agent: *\nAllow: /\n"));
```

`Asset.file(...)` reads bytes explicitly at registration time. Byte-backed assets flow through compilation and publishing together.

Use `Image.of(src, alt).dimensions(width, height)` to reserve layout space and supply accessible text. Images load lazily and decode asynchronously by default. For the primary above-the-fold image, wrap it with [`HeroImage.of(image)`](documents.md#preload-a-hero-image).

Style an `Image` directly or pass a shared block to `styles(...)`. Use `element(...)` for ARIA attributes, references and transition keys. Both routes configure the same `<img>` in call order.

```java
Image.of("/assets/divider.svg", "")
    .dimensions(640, 8)
    .element(img -> img.ariaHidden(true))
    .inlineSize(pct(100));
```

The compiler requires non-empty `alt` text and explicit dimensions or an aspect ratio. When an image comes from an external or user-supplied source whose intrinsic dimensions are unknown at authoring time, opt out of `image-dimensions` explicitly with `.unknownDimensions()` on `Image` or `Elements.img(...)` rather than guessing a fixed ratio. Decorative images must use empty `alt` text paired with `role(Role.PRESENTATION)` or `ariaHidden(true)`.

### Offer multiple resolutions

Use width candidates for a variable-width image. The browser evaluates the
HTML `sizes` expression against the viewport and uses the expected slot width
and device pixel ratio to select a file.

```java
var photos = ImageSources.widths("(min-width: 60rem) 45vw, 100vw",
    new ImageSources.Width("/assets/coast-small.webp", 540),
    new ImageSources.Width("/assets/coast.webp", 1080));
var photo = Image.of("/assets/coast.webp", "Lighthouse at dusk")
    .dimensions(1080, 600).sources(photos);
```

The width descriptor is the intrinsic width of each file in pixels.
For lazy images sized by their container, `"auto, 100vw"` lets supporting
browsers use the rendered width and supplies a fallback for other browsers.
[Cropped images](#choose-sizes-for-a-crop) need a different expression.
Use a viewport-based expression for an eager hero. Tessera checks that
`sizes` is nonblank. The browser interprets the expression.

For an image with a fixed display size, specify density candidates instead.
The original `src` supplies the 1x file unless you include a 1x candidate.

```java
Image.of("/assets/mark.png", "Trail guide").dimensions(48, 48)
    .sources(ImageSources.densities(
        new ImageSources.Density("/assets/mark@2x.png", 2),
        new ImageSources.Density("/assets/mark@3x.png", 3)));
```

Each call to `sources` replaces the previous set. Descriptors must be positive
and unique. Register every local variant as an asset. The compiler checks
the URLs in `srcset` and `imagesrcset`, including on raw elements. When supplying
your own candidates, use files with the stated intrinsic widths and the same
composition and aspect ratio to preserve focal points.

### Generate image files during the build

For a local static JPEG or PNG, `image.ImageVariants` produces the files, dimensions
and width descriptors in one operation on the JVM. A named module using
generation needs `requires java.desktop;`. It works in a headless build.
The browser sees a normal responsive image. Try `tessera examples check images`.

```java
var original = Asset.file("/images/coast.jpg", Path.of("art/coast.jpg"));
var coast = ImageVariants.of(original, "(min-width: 60rem) 45vw, 100vw", 480, 960, 1440);
var hero = HeroImage.of(coast.image("Lighthouse at dusk"));
var home = SiteRoute.of("/", "The coast", hero);
var site = SiteDefinition.of(home).withAssets(coast.assets());
```

Call this once while assembling the site. Each `image(alt)` creates a fresh
component. The largest result supplies `src`, `width` and `height`. To mix
compositions, pass `coast.width()`, `coast.height()` and `coast.sources()` to
`Picture.at` and register the assets from all compositions. The supplied
`sizes` should describe the drawn width, including any crop.

The input path sets the output directory and filename stem. The original
stays local unless you explicitly publish it. Each output filename includes
its width and a hash of the encoded bytes. Widths are positive, capped at
the source width after EXIF orientation, deduplicated and sorted. Every
result keeps the original aspect ratio to the nearest pixel. Generation
applies orientation to the pixels, preserves PNG transparency and encodes
JPEG at 90% quality. At the source width, an upright image keeps its original
encoding and color profile when that is smaller. Generation drops all other
source metadata and rejects animated PNG and multi-picture JPEG. The source is limited to 64 MiB and 40 million pixels.
The combined outputs are limited to 80 million pixels per operation.

To reuse work across builds, substitute
`ImageVariants.cached(Path.of("target/image-cache"), original, "100vw", 480, 960)`.
Use a private build directory outside the published site. Each encoded width
is cached by source contents, format, transformation version and JDK version.
Changing just the layout or adding one width reuses existing results.
Removing the cache forces a fresh encode.

### Change composition with the viewport

Use `Picture` when the artwork itself changes. The example starts with a square detail,
switches to a landscape at 640 CSS pixels, and offers two resolutions of a panorama from
1024 CSS pixels up.

```java
var detail = Image.of("/assets/detail.jpg", "Fishing boats in the harbor")
    .dimensions(480, 480)
    .inlineSize(pct(100));
var panorama = ImageSources.widths("100vw",
    new ImageSources.Width("/assets/harbor.jpg", 1280),
    new ImageSources.Width("/assets/harbor-large.jpg", 2560));
var cover = Picture.of(detail)
    .at(640, 960, 640, ImageSources.single("/assets/boats.jpg"))
    .at(1024, 1280, 480, panorama);
```

The first argument to `at` is the minimum **viewport** width. The next two give the intrinsic
dimensions of that composition. Use positive, increasing breakpoints. Each range includes
its lower boundary and ends just before the next one, with no gap at fractional widths.
The browser can choose artwork before measuring the container.

Keep the same subject across the images. They share one alt text, one set of styles and
one loading policy on the fallback `img`:

- **Ratio:** set `dimensions` on the fallback. A CSS `aspect-ratio` would stretch the other
  compositions, so the compiler reports
  [`picture-ratio`](rules.md#picture-ratio). To crop every composition
  to one ratio, add `objectFit(ObjectFit.COVER)`.
- **Focus:** `ImageFocus.crop` computes one position from the fallback's coordinates and
  applies it to every source. Use it only when the subject sits at the same relative point
  in artwork of the same ratio. Otherwise prepare each file with the crop you want.

A `source` has no implicit 1x file, so include one
when using density descriptors. For a primary image use [HeroImage.of(cover)](documents.md#preload-a-hero-image).
Register every local file with the site.

### Keep a subject in view across crops

Use the original artwork's coordinate system. In this example the lantern
sits at (720, 210) measured from the upper left of a 1080 by 600 illustration.
The same point drives both crops.

```java
var frame = Container.named("headland", Container.Type.INLINE_SIZE);
var lantern = new ImageFocus(1080, 600, 720, 210);
div().container(frame).child(
    Image.of("/assets/coast.svg", "Lighthouse at dusk")
        .styles(lantern.crop(1, 1))
        .on(frame.atLeast(px(480)), lantern.crop(3, 1)));
```

Run `tessera examples check crop` for the [complete example](../examples/static/example/Crop.java).

The initial crop reserves space with `aspect-ratio`. The image fills its
parent's inline size and uses `object-fit: cover`. Tessera computes
`object-position` for each ratio so the subject is centered on the cropped
axis as far as the image edges allow. The other axis remains fully visible.
Put padding and borders on a surrounding element to keep the ratio exact.

For direct control, `objectPosition(CssLength.pct(25), CssLength.pct(50))`
aligns the image's quarter point with the box's quarter point horizontally
and centers it vertically. These percentages describe alignment, which
differs from centering a particular source pixel.

#### Choose sizes for a crop

`sizes` must describe the width at which the browser draws the whole image,
including the part that the crop hides. A crop that is narrower in proportion
than the source draws the image wider than its box. Multiply the slot width by
the source ratio divided by the crop ratio:

| Source | Crop | Factor | `sizes` for a slot of `100vw` |
| --- | --- | --- | --- |
| 1080 by 600 | 1 to 1 | 1.8 / 1 = 1.8 | `180vw` |
| 1080 by 600 | 3 to 1 | none: the sides are not cropped | `100vw` |

When one image switches between crops, use the largest drawn width. Do not use
`auto` for a crop narrower than the source: Chromium measures the box and can
choose a file that is too small.

### Self-host fonts

A `FontFace` describes a single `@font-face` rule. Supply equivalent files in
browser preference order. Use **separate faces** with the same family for scripts
or subsets, so the browser loads those files only when their characters appear.
Tessera publishes the files you supply and declares `font-display: swap`.

```java
var latin = Asset.file("/fonts/latin.woff2", Path.of("fonts/latin.woff2"));
var fallback = Asset.file("/fonts/latin.woff", Path.of("fonts/latin.woff"));
var greek = Asset.file("/fonts/greek.woff2", Path.of("fonts/greek.woff2"));
var withFonts = site.withFonts(
    FontFace.of("Inter", latin, fallback)
        .withWeight(100, 900)
        .withUnicodeRange("U+0-FF", "U+20AC")
        .withPreload(latin),
    FontFace.of("Inter", greek)
        .withWeight(100, 900)
        .withUnicodeRange("U+370-3FF", "U+1F??"));

var theme = Theme.defaults()
    .with(Tokens.FONT_BODY, FontStack.of(FontStack.named("Inter"), FontStack.Generic.SYSTEM_UI));
```

Each range is a CSS code point, inclusive interval or trailing wildcard up to
`U+10FFFF`. Omit the restriction for a full font. Ranges describe the coverage
of files that have already been subset. Tessera infers format hints for WOFF2,
WOFF, TrueType and OpenType files. Faces and ordinary site assets may share
a path when their bytes and content type agree.

For a variable font with a width axis, declare the available range with `withStretch(62.5, 125)` and select a width on an element with `fontStretch(87.5)`. Both take finite, nonnegative percentages of normal width. Use the range supported by the font file. The compiler accepts widths below 50% and above 200%.

Pass one of the face’s sources to `withPreload(file)` only if it is needed on the
first screen of **every** page. This publishes a single cross-origin font preload
per selected file and bypasses the browser’s choice to defer a subset.
See `tessera examples show site` for an application with an optional font directory.

## Write links as browser URLs

Site validation resolves local URLs in `href`, `src`, `poster`, `action`, `formaction`, `srcset` and `imagesrcset`, also in raw HTML, against the source route's public `documentUri()`.

- Query strings remain in output but are ignored during target lookup.
- Percent-encoded paths and fragments are decoded for comparison (`+` in a fragment stays `+`).
- Explicit `index.html` links are accepted for directory routes.
- With `withBaseUrl`, absolute and protocol-relative URLs matching the site's scheme, host, effective port and path get the same checks as local URLs. Others are skipped. A relative link that climbs out of the site's path is reported. Without a base URL the compiler skips URLs with an authority.

| Source route | Authored link | Validated destination |
| --- | --- | --- |
| `/guides/start` | `../install?mode=full#requirements` | Route `/guides/install`, ID `requirements` |
| `/guides/start.html` | `?mode=full#requirements` | Same HTML file, ID `requirements` |
| `/` | `/guides/caf%C3%A9/#caf%C3%A9%2Bintro` | Route `/guides/café`, ID `café+intro` |
| `/guide` | `../assets/manual%20v1.pdf?download=1` | Asset `/assets/manual v1.pdf` |

Define route and asset paths in unescaped logical form (such as `/guides/café`) and URL-encode them in links. Use `asset.url()` for the encoded link, including filenames with spaces or percent signs. Keep `asset.path().value()` for a lookup in `CompiledSite.assets()`. Every path the compiler accepts is an `OutputPath`: it starts with `/`, has no empty, `.` or `..` segment (a final `/` is allowed), and holds no `\`, `?`, `#`, `*` or control character. Routes are normalized first, so `guide/` becomes `/guide`. Paths that differ only in letter case collide, because macOS and Windows disks usually ignore case. Duplicate routes, file path collisions, missing targets, missing fragments, and malformed URLs report [compilation diagnostics](diagnostics.md).

### Combine static pages with a backend

```java
var site = SiteDefinition.of(routes)
    .withBaseUrl(URI.create("https://nthings.dev"))
    .withDynamicRoutes("/api/confluence-adf.json", "/api/github/activity")
    .withRedirect("/old-guide", "/guide/");
```

`withDynamicRoutes` replaces the set of endpoints served by your application. Use exact root-relative paths, including any trailing slash. Query strings and fragments do not participate in endpoint matching. These declarations allow links and form targets without creating pages, search results, sitemap entries or preview handlers. Browsers do not prefetch or prerender these endpoints, so hovering over a link such as `/logout` sends no request.

Each `withRedirect` adds one permanent redirect. Endpoints and redirects use only letters, digits and `_~.-/`, since host rule files hold them verbatim. A path cannot be both an endpoint and a redirect, and a redirect cannot point at another redirect; both throw `IllegalArgumentException` when the site is defined. The destination must resolve directly to a page, asset or declared endpoint, or compilation reports `invalid-redirect` before any page renders. Links through redirects retain fragment validation for static pages. The preview server returns HTTP 301 and preserves the query. Deploy the generated `/_redirects` file on hosts that support it or apply `compiled.redirects()` in your backend.

## Add navigation and search

The compiler builds `search-index.json` automatically from routes and [outlined headings](documents.md#outline-headings-and-build-a-table-of-contents) (`Section` and outlined `Heading` elements), independent of `TableOfContents`.

`SiteNavigation` (in `dev.nthings.tessera.site`) derives navigation components from the pages that a [layout](#share-a-layout) receives, or from `site.routes()`:

- `SiteNavigation.searchPalette(pages, "Pages")` groups included routes by search category, using "Pages" as the default.
- `SiteNavigation.docPager(pages, page.address())` links adjacent visible routes in the current navigation group, in declaration order.

### Know the current page in a component

A layout receives the address of the page as `page.address()`. Inside a `DocumentComponent` or `DocumentScope`, `context.address()` returns the same `PageAddress`, so a component can mark its own links:

```java
DocumentComponent guides =
    context -> {
      var here = context.address().orElseThrow();
      return nav(
              Stream.of("/guide/", "/faq/")
                  .map(href ->
                      a(href, href)
                          .onlyIf(here.isCurrent(href), a -> a.ariaCurrent(AriaCurrent.PAGE))))
          .ariaLabel("Guides");
    };
```

| `PageAddress` member | Value for route `/guide` under `withBaseUrl(URI.create("https://example.com"))` |
| --- | --- |
| `routePath()` | `/guide` |
| `documentUri()` | `/guide/` |
| `absoluteUrl()` | `https://example.com/guide/` (empty without a base URL) |
| `absoluteUrl(URI.create("/og.png"))` | `https://example.com/og.png`, under the path of the base URL if it has one |
| `isCurrent(href)` | `true` for `/guide`, `/guide/`, `/guide/index.html`, `./`, `#install`, and same-origin absolute URLs of the page |

`isCurrent` resolves the link against `documentUri()` exactly as [site link validation](#write-links-as-browser-urls) does, ignoring the query and fragment. A page compiled on its own with `Compiler.forPage()` has no address, so `context.address()` is empty.

You can also populate `SearchPalette` manually with custom groups, descriptions, and badges:

```java
var search =
    SearchPalette.of()
        .scopeId("guide-search")
        .placeholder("Search pages and sections...")
        .item("Guide", "/guide/#installation", "Installation")
        .item(
            "Guide",
            SearchPalette.Item.of("/guide/#publishing", "Publishing")
                .withDescription("Upload the generated site")
                .withBadge("New"));

main(search.triggerButton(), Documents.deferred(search, 10));
```

For a narrow bar, use `triggerIcon()`. The trigger label names the icon. It advertises the same shortcuts as `triggerButton()` and leaves out the visible key hint.

By default, a palette filters its own links. To search the full site from a static page, give it the generated index URL. Add keywords to routes for synonyms or tags.

```java
var guide = SiteRoute.of("/guide", "Guide", body).withSearch(SearchMetadata.of("Guide").withKeywords("manual", "setup"));
var routes = List.of(home, guide);
var search = SiteNavigation.searchPalette(routes, "Pages")
    .index("/search-index.json")
    .ranking(new SearchPalette.Ranking(8, 4, 2, 1));
```

The first nonempty query loads the index, and the page stays responsive while a large one is prepared. The original links remain available during loading, if fetching fails, and when the query is cleared. Each term must match. The default weights above apply to title, keywords, description and body respectively. Set a weight to zero to exclude a field. Results with equal scores keep document order. A section can match its parent page's metadata and must also match a term in its own title or prose. Body matches show an excerpt with the match marked.

Selecting a result opens its heading anchor. For a body match, the link also carries a [text fragment](https://developer.mozilla.org/en-US/docs/Web/URI/Reference/Fragment/Text_fragments), so the browser scrolls to the matched phrase, marks it, and opens the closed tab or `<details>` that holds it. Where the phrase cannot be told apart from an earlier one, the heading anchor applies.

Each JSON entry has a logical `path`, published `url`, `title`, optional `description` and `category`, `keywords`, introductory `text` and `headings`. Each heading has an `id`, `title`, `level` and the `text` up to the next outlined anchor. The compiler skips navigation, dialogs, hidden content other than `hidden="until-found"`, preformatted blocks, raw HTML and footers when collecting prose. Add `.attr("data-search-ignore", "")` to exclude a subtree's prose, for example a diagram source.

The trigger lists the palette's shortcuts in `aria-keyshortcuts` and shows a hint for the first one. `shortcuts(Shortcut.MOD_K, Shortcut.SLASH)` is the default; `Shortcut.ALT_K` also sets `accesskey="k"`, and `shortcuts()` with no arguments leaves only the button.

| User action | Behavior |
| --- | --- |
| Press a shortcut from `shortcuts(...)` (by default `Ctrl+K`, `Cmd+K` on Apple platforms, or `/` outside a text field) | Open the first search palette whose trigger advertises it |
| Type query words | Filter by group, title, and description (case- and accent-insensitive) |
| Clear query | Restore all entries |
| Press Up or Down arrow | Move focus through matching links |
| Press Enter in input | Navigate to the first matching link |
| Press Enter on a link | Follow the focused link |
| Press Escape | Close the dialog |

See [Browser support](browser-support.md#component-scripts) for the bundled module lifecycle.

## Host integration

Every compiled site publishes `/_headers`, the header rules file Cloudflare Pages and Netlify read:

```text
/*
  X-Content-Type-Options: nosniff
  Referrer-Policy: strict-origin-when-cross-origin
/editor/
  Content-Security-Policy: default-src 'self'; script-src 'self' 'wasm-unsafe-eval'; ...
/assets/*
  Cache-Control: public, max-age=31536000, immutable
```

- `/*` carries the site headers. Replace the defaults with `withHeaders`, for example to add a `Content-Security-Policy` or `Permissions-Policy`, or pass an empty map to send none.
- Files the compiler names by content hash (the stylesheet, page scripts, vendored modules, browser bundles and speculation rules) are cached for a year as `immutable`. A directory holding only such files gets one `dir/*` rule; a hashed file beside your own assets gets its own rule, so registered files keep the host's default caching. Own assets in `/assets` leave the generated `/assets/styles/*` and `/assets/scripts/*` as they are.
- Routes with their own deployment headers, such as browser-bundle pages, get a rule at their public URL. Cloudflare Pages combines it with `/*`, and the preview server does the same. Cloudflare Pages ignores the rules after the first 100, so those of pages come before the cache rules.

### Replace the policy of browser-bundle pages

Each page with a [browser bundle](browser-rendering.md) gets a `Content-Security-Policy` that allows what the page needs. If `withHeaders` sets a `Content-Security-Policy`, yours applies to every page and the compiler writes none. This lets you allow another origin, such as an API:

```java
var headers = new LinkedHashMap<>(SiteDefinition.DEFAULT_HEADERS);
headers.put(
    "Content-Security-Policy",
    "default-src 'self'; script-src 'self' 'wasm-unsafe-eval';"
        + " style-src 'self' 'sha256-Gf7GwWFMdNGCTu6tqOt5jY3AwXItYXg3NVhcuQZ77QY=';"
        + " connect-src 'self' https://api.example.com; object-src 'none'");
var site = SiteDefinition.of(routes).withHeaders(headers);
```

Your policy must then allow what those pages load:

| Source | Directive | Needed for |
| --- | --- | --- |
| `'wasm-unsafe-eval'` | `script-src` | Compiling the WebAssembly image. Without it, the build reports a [`wasm-policy`](rules.md#wasm-policy) warning. |
| `'self'` | `script-src` and `connect-src` | Loading the launcher and the image |
| `'self'` | `style-src` | The stylesheet, along with the hash of the [page transition rule](#allow-the-page-transition-rule) |
| The SHA-256 hash of each inline script or style | `script-src` or `style-src` | The import map of [vendored modules](documents.md#import-a-vendored-module), `Documents.script(...)` and authored `<style>` elements |

A directive you leave out falls back to `default-src`. The compiler checks only WebAssembly.

### Replace the host's error page

Add a not-found route to replace the host's generic error page:

```java
SiteRoute.notFound("Not found", main(h1("Page not found"), a("/", "Home")));
```

It is an ordinary route at `/404.html`, hidden from navigation and search, which Cloudflare Pages, Netlify and GitHub Pages serve with status 404 for a URL that matches nothing. It gets no canonical link or `og:url` unless its document sets a canonical URL, so it stays out of `sitemap.xml`. Because the host serves it at any depth, a relative link on it reports `not-found-relative-link`; start links with `/`. An asset at `/_headers` reports `file-path-collision`.

## Publish and preview

Write to a dedicated directory such as `target/site` with `SiteWriter.writeToDirectory(compiled, output)`. The default `SiteWriter.Cleanup.REPLACE` removes stale output and retains top-level dot entries it did not publish, such as `.git`. Use `SiteWriter.writeToDirectory(compiled, output, SiteWriter.Cleanup.PRESERVE)` to keep other unrelated files too. A preserved file that would have to become a directory, or vice versa, aborts publication.

The writer marks each directory it fills with a `.tessera-site` file. The compiler reserves that top-level path and rejects any output that would use it as a file or directory with `file-path-collision`. The marker lists the published files, so `REPLACE` also removes stale dot entries of an earlier build, such as `.well-known/security.txt`, and keeps the rest. `REPLACE` accepts a directory that has this marker, is new, or holds only dot entries. It refuses any other directory with an `IllegalArgumentException` and changes nothing, so a mistyped path cannot delete your files. Keep the marker when you commit or copy the output to a place you publish to again. `PRESERVE` leaves no marker in a directory that holds other files, so a later `REPLACE` refuses it.

Use one writer per directory. The writer stages the complete output beside the destination. Replacing an existing directory takes two atomic moves, so a reader can briefly see a missing directory. If the second move fails, the writer attempts to restore the previous tree and reports its backup path if recovery fails. Allow space for both trees and use a filesystem that supports atomic directory moves. Upload the finished directory after the writer returns.

- Enable directory indexes and redirect extensionless directory paths (such as `/guide`) to trailing slashes (`/guide/`). Cloudflare Pages and Netlify do this by default.
- On a host that does not read `_headers`, apply `compiled.siteHeaders()` to every response and `compiled.headers()` to the routes that mount [browser bundles](browser-rendering.md#publish-a-browser-bundle).
- An external asset base relocates generated assets inside the site. For a site under a path, [set it in the base URL](#publish-under-a-path).

To preview a compiled site in memory with accurate headers and redirects:

```java
try (var server = SitePreviewServer.start(compiled, 8080)) {
  // Serves http://127.0.0.1:8080/ until closed
}
```

`SitePreviewServer` binds to loopback, serves the fixed compiled snapshot with `Cache-Control: no-store`, redirects directory paths while preserving query strings, accepts `index.html` aliases, applies `siteHeaders()` and compiled `headers()`, and answers unknown paths with the not-found page and status 404.

To rebuild while you write, pass a build function and the directories to watch instead of a compiled site:

```java
try (var server = SitePreviewServer.watch(8080, () -> compiler.compile(site()), Path.of("content"))) {
  // Rebuilds when a file under content/ changes, and reloads open pages
}
```

Changes within 100 ms of each other cause one rebuild. A failed rebuild prints its stack trace and keeps serving the last good site. Pages load a small script from `/_tessera/live.js` that checks `/_tessera/version` and reloads after a rebuild. This in-process example rereads content files. Use [`tessera serve`](cli.md#preview-and-recover-from-an-edit) for Java source edits. The CLI recompiles the project and runs a fresh worker for each build.

To inspect the written showcase directory as a static host sees it:

```sh
tessera build
jwebserver -b 127.0.0.1 -d target/site -p 8081
```

Continue with [Diagnostics](diagnostics.md) to troubleshoot errors or [Browser rendering](browser-rendering.md) to embed live Java views.
