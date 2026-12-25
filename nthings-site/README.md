# nthings.dev

The site as a Tessera consumer. It has its own Maven parent and resolves Tessera and adf4j from the local Maven repository, so it can move to a repository of its own as it is.

| Directory | Holds |
| --- | --- |
| `lab` | The design tokens and the adf4j bench. It is compiled twice: for the JVM, which writes the bench into the page, and to WebAssembly, which runs it there |
| `site` | The pages, the diagrams and the content |
| `worker` | The Cloudflare Worker that serves the files and fetches public Confluence pages for the bench |

## Build

Install Tessera first, from the root of its repository:

```sh
./mvnw -Pwasm -pl tessera,tessera-compiler,tessera-markdown,tessera-wasm install
```

Then, here, with the GraalVM and Binaryen that [browser rendering](../docs/browser-rendering.md#build-and-verify-the-showcase) names:

```sh
just lab      # compile the bench to WebAssembly, about a minute
just serve    # build the site and serve it at http://localhost:8080
just test     # run every test
```

`just site` clones the documented projects from GitHub into `site/target/sources`. With `just site --local <dir>`, an absolute path, it reads `origin/main` of the clones in that directory instead.

## Content

Each project keeps its documentation in its own `docs/` directory; `site/content/sources.yaml` names the projects. The site reads them from Git and shows the commit it read. Posts and the pages of projects without a repository are in `site/content`.
