# Astro homepage rebuild

Tessera reimplementation of the [astro.build](https://astro.build/) marketing homepage. Inner Astro pages and [docs.astro.build](https://docs.astro.build/) are out of scope; links leave this site.

The live homepage reports Astro v7.5.2. This rebuild copies the visible homepage sections: header, hero, announcement, CTAs, install chip, logo wall, feature sections, themes, agencies, sponsors, and footer.

## Build and preview

Use JDK 25 and Maven on PATH. From the repository root, install the local Tessera build and select this standalone site.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd astro-homepage
tessera build --resolve --sizes --output target/site-cli
tessera --json routes --reuse
tessera serve --reuse --port 8090
```

Open `http://127.0.0.1:8090/`.

## Responsive images

The build derives PNG dimensions, candidate URLs and `srcset` from the images in `src/main/resources/assets`. Generated files are cached under `target/image-cache` outside the published directory. Theme cards use their actual layout width for lazy loading. The `sizes` fallback follows the one, two and three column grid. The original Darkrise WebP stays in its supplied format.

Open a theme category at a 390 px viewport and inspect a preview’s `currentSrc`. A regular display can fetch the 400 px candidate. A higher density display can select a larger file. The decorative background keeps its CSS dimensions and blur while its preload and image reference the same smaller file.

## Browser journeys

Use the keyboard to visit the last, first and next ecosystem tabs and focus the first feature. The gallery plan opens the commerce category at twice the default pixel density.

Install Chromium and Firefox with `tessera browsers install chromium` and `tessera browsers install firefox`. Review the plans in `journeys/` before running them. Omit `--run` to validate a plan without starting a browser.

```sh
id=$(tessera --json prepare | jq -er '.data.snapshot.id')
for engine in chromium firefox; do
  tessera --json journey / --snapshot "$id" --engine "$engine" --plan journeys/ecosystem.json --run
  tessera --json journey / --snapshot "$id" --engine "$engine" --plan journeys/gallery.json --run
done
```

Use the same publication for a layout check at phone and desktop widths.

```sh
tessera --json inspect / --snapshot "$id" --press Tab --press Enter --width 390 --width 1440 --selector main --layout
```

## Check the published files

Run `tessera --json build --sizes --output target/site-cli` to inspect the same build from a script. The report in `data.sizes` counts each published file once before HTTP compression. Use `files` to find the largest assets and `htmlBytes` to compare page output across builds. The site total includes every route.
