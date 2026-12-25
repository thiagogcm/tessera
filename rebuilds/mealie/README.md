# Mealie documentation rebuild

Static Tessera copy of [mealie.io](https://mealie.io/) (Zensical 0.1.6): the marketing homepage, the introduction docs page, and the shared chrome.

This directory is not a parent Maven module, so it stays isolated from other site rebuilds.

## Build and preview

From the Tessera repository root, with JDK 25:

```sh
./mvnw -pl tessera,tessera-compiler,tessera-markdown -am install -DskipTests
./mvnw -f rebuilds/mealie/pom.xml compile exec:java -Dexec.args="$PWD/rebuilds/mealie/target/site"
jwebserver -b 127.0.0.1 -d rebuilds/mealie/target/site -p 8090
```

Open `http://127.0.0.1:8090/` and `http://127.0.0.1:8090/documentation/getting-started/introduction/`.

Search uses Tessera's palette (`Ctrl+K` or `/`). Other documentation URLs open the live Mealie site.
