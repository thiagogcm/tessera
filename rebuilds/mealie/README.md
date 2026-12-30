# Mealie documentation rebuild

Static Tessera copy of [mealie.io](https://mealie.io/) (Zensical 0.1.6): the marketing homepage, the introduction docs page, and the shared chrome.

This directory is not a parent Maven module, so it stays isolated from other site rebuilds.

## Build and preview

Use JDK 25 and Maven on PATH. From the repository root, install the local Tessera build and select this standalone site.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd rebuilds/mealie
tessera build --resolve --sizes --output target/site-cli
tessera --json routes --reuse
tessera serve --reuse --port 8090
```

Open `http://127.0.0.1:8090/` and `http://127.0.0.1:8090/documentation/getting-started/introduction/`.

Search uses Tessera's palette (`Ctrl+K` or `/`). Other documentation URLs open the live Mealie site.

## Type and content

The two Roboto weights used above the fold preload their Latin WOFF2 files. Other weights and Roboto Mono load on demand. Separate Unicode ranges let the original fonts cover additional scripts. Emoji in the introduction can go straight to the system font. The [font license](src/main/resources/fonts/OFL.txt) covers the originals and their subsets.

The subsets are checked in. To regenerate them after replacing the TrueType sources, run this in `src/main/resources/fonts` with FontTools and Brotli installed.

```sh
for face in roboto-*.ttf
do
  pyftsubset "$face" --flavor=woff2 --unicodes='U+0000-00FF,U+2000-25FF' --layout-features='*' --output-file="${face%.ttf}-latin.woff2"
done
```

Keep the Unicode ranges in `MealieSite` in sync with the fonts’ character maps. The site shares one stylesheet across the homepage, introduction and 404 page. Markdown diagnostics identify the imported introduction and retain its original file and line.

## Keyboard inspection

Install Chromium with `tessera browsers install chromium`. The first command checks that **Skip to content** is visible on focus and moves focus to the article. The second exercises the controls on the same page. On mobile, open the navigation drawer and move from Close to the Mealie link.

```sh
tessera --json inspect /documentation/getting-started/introduction/ --reuse --press Tab --press Enter --width 390 --width 1440 --selector main --layout
tessera --json inspect /documentation/getting-started/introduction/ --reuse --from 'button[aria-label=Navigation]' --press Enter --press Tab --width 390 --selector 'dialog:modal' --accessibility
```

## Check the published files

Run `tessera --json build --sizes --output target/site-cli` to inspect the same build from a script. The report in `data.sizes` counts each published file once before HTTP compression. Use `files` to find the largest assets and `htmlBytes` to compare page output across builds. The site total includes every route.
