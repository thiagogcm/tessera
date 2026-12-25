# Redux site rebuilt with Tessera

Static rebuild of [redux.js.org](https://redux.js.org/) with Tessera. The homepage and
[Getting Started](https://redux.js.org/introduction/getting-started) are full pages. Shared chrome
matches the live Docusaurus 3.10.2 layout: top nav, library dropdown, search, color mode, docs
sidebar, breadcrumbs, table of contents, and footer.

Other Redux docs routes exist as chrome-complete stubs so sidebar and pager links stay local. Their
body text is not copied from the full docset.

## Build

From the Tessera repository root, install the local Tessera artifacts, then compile this site:

```sh
./mvnw -pl tessera-markdown -am install -DskipTests
./mvnw -f rebuilds/redux/pom.xml compile exec:java -Dexec.args="$PWD/rebuilds/redux/target/site"
```

Preview:

```sh
jwebserver -b 127.0.0.1 -d rebuilds/redux/target/site -p 8088
```

Open `http://localhost:8088/` and `http://localhost:8088/introduction/getting-started/`.

Search uses Tessera's palette (`Ctrl+K` or `/`). Color mode cycles system, light, and dark.
