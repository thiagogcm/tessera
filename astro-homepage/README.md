# Astro homepage rebuild

Tessera reimplementation of the [astro.build](https://astro.build/) marketing homepage. Inner Astro pages and [docs.astro.build](https://docs.astro.build/) are out of scope; links leave this site.

The live homepage reports Astro v7.5.2. This rebuild copies the visible homepage sections: header, hero, announcement, CTAs, install chip, logo wall, feature sections, themes, agencies, sponsors, and footer.

## Build and preview

Use JDK 25 and Maven on PATH. From the repository root, install the local Tessera build and select this standalone site.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd astro-homepage
tessera build --resolve --output target/site-cli
tessera --json routes --reuse
tessera serve --reuse --port 8090
```

Open `http://127.0.0.1:8090/`.

With Chromium installed via `tessera browsers install chromium`, compare the published layout at two widths.

```sh
tessera --json inspect / --reuse --selector main --property width --width 390 --width 1440
```
