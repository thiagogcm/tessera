# Starlight rebuild

English reimplementation of [starlight.astro.build](https://starlight.astro.build/) with Tessera.
The splash homepage and Getting Started page share Starlight chrome: header, search, theme
control, language label, sidebar, and on-this-page outline.

This directory is self-contained. It depends on the Tessera snapshot jars from the parent
repository and does not join the Maven reactor, so other rebuilds can sit beside it.

## Build

From the Tessera repository root, install the library modules once:

```sh
./mvnw -pl tessera,tessera-compiler,tessera-markdown -am -DskipTests install
```

Then compile the site:

```sh
cd starlight-rebuild
mvn -q compile exec:java -Dexec.args="target/site"
```

## Preview

```sh
cd starlight-rebuild
mvn -q compile exec:java -Dexec.args="--serve 8088"
```

Open `http://127.0.0.1:8088/` and `http://127.0.0.1:8088/getting-started/`.

Search uses Tessera’s palette (`Ctrl+K` or `/`). Theme uses a Starlight-style Auto / Light / Dark
select backed by Tessera’s `data-color-scheme` attribute. Package-manager samples use Tessera
content tabs. Navigation is full page loads.
