# Mealie documentation rebuild

Static Tessera copy of [mealie.io](https://mealie.io/) (Zensical 0.1.6): the marketing homepage, the introduction docs page, and the shared chrome.

This directory is not a parent Maven module, so it stays isolated from other site rebuilds.

## Build and preview

Use JDK 25 and Maven on PATH. From the repository root, install the local Tessera build and select this standalone site.

```sh
./mvnw -Pcli -pl tessera-cli -am clean install -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
cd rebuilds/mealie
tessera build --resolve --output target/site-cli
tessera --json routes --reuse
tessera serve --reuse --port 8090
```

Open `http://127.0.0.1:8090/` and `http://127.0.0.1:8090/documentation/getting-started/introduction/`.

Search uses Tessera's palette (`Ctrl+K` or `/`). Other documentation URLs open the live Mealie site.

## Keyboard inspection

Install Chromium with `tessera browsers install chromium`. The first command checks that **Skip to content** is visible on focus and moves focus to the article. The second exercises the controls on the same page. On mobile, open the navigation drawer and move from Close to the Mealie link.

```sh
tessera --json inspect /documentation/getting-started/introduction/ --reuse --press Tab --press Enter --width 390 --width 1440 --selector main --layout
tessera --json inspect /documentation/getting-started/introduction/ --reuse --from 'button[aria-label=Navigation]' --press Enter --press Tab --width 390 --selector 'dialog:modal' --accessibility
```
