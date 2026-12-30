# Starlight rebuild

English reimplementation of [starlight.astro.build](https://starlight.astro.build/) with Tessera.
The splash homepage and Getting Started page share Starlight chrome: header, search, theme
control, language label, sidebar, and on-this-page outline.

This directory is self-contained. It depends on the Tessera snapshot jars from the parent
repository and does not join the Maven reactor, so other rebuilds can sit beside it.

## Build and preview

Use JDK 25 and Maven on PATH. From the repository root, install the local Tessera build and select this standalone site.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd starlight-rebuild
tessera build --resolve --sizes --output target/site-cli
tessera --json routes --reuse
tessera serve --reuse --port 8088
```

Open `http://127.0.0.1:8088/` and `http://127.0.0.1:8088/getting-started/`.

Search uses Tessera’s palette (`Ctrl+K` or `/`). Theme uses a Starlight-style Auto / Light / Dark
select backed by Tessera’s `data-color-scheme` attribute. Package-manager samples use Tessera
content tabs. Navigation is full page loads.

## Stylesheets

The splash is a `DocumentScope`. Its hero, feature grid, logo wall, testimonials and responsive rules are compiled with the home route. The shared stylesheet covers the common page shell. Open Getting Started directly to check the docs without warming the home cache. Resizing across the tablet breakpoint should preserve the sidebar and the content outline.

## Keyboard inspection

Install Chromium with `tessera browsers install chromium`. The first command checks that **Skip to content** is visible on focus and moves focus to the main content. The second exercises the controls on the same page. Open search, move to a result and dismiss the palette. Check that focus returns to the site title.

```sh
tessera --json inspect /getting-started/ --reuse --press Tab --press Enter --width 390 --width 1440 --selector main --layout
tessera --json inspect /getting-started/ --reuse --from .site-title --press Control+k --press ArrowDown --press Escape --width 390 --width 1440 --selector main --layout
```

## Check the published files

Run `tessera --json build --sizes --output target/site-cli` to inspect the same build from a script. The report in `data.sizes` counts each published file once before HTTP compression. Use `files` to find the largest assets and `htmlBytes` to compare page output across builds. The site total includes every route.
