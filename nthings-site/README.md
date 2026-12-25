# nthings.dev

The site as a Tessera consumer. It has its own Maven parent and resolves Tessera, adf4j and otlp4j from the local Maven repository, so it can move to a repository of its own as it is.

| Directory | Holds |
| --- | --- |
| `lab` | The design tokens and the benches of adf4j and otlp4j. It is compiled twice: for the JVM, which writes the benches into their pages, and to WebAssembly, one file for each bench, which runs them there |
| `site` | The pages, the diagrams and the content |
| `worker` | The Cloudflare Worker that serves the files and fetches public Confluence pages for the bench |

## Build

Install Tessera first, from the root of its repository:

```sh
./mvnw -Pwasm -pl tessera,tessera-compiler,tessera-markdown,tessera-wasm install
```

Then otlp4j, from the root of a clone at the commit that `otlp4j.version` in `pom.xml` ends with:

```sh
./mvnw -Drevision=0.1.0-2924e825 -DskipTests -am install \
  -pl otlp4j-model,otlp4j-core,otlp4j-service,otlp4j-components,otlp4j-proto,otlp4j-codec
```

Then, here, with the GraalVM and Binaryen that [browser rendering](../docs/browser-rendering.md#build-and-verify-the-showcase) names:

```sh
just lab      # compile the benches to WebAssembly, a few minutes
just serve    # build the site and serve it at http://localhost:8080
just test     # run every test
```

`just site` clones the documented projects from GitHub into `site/target/sources`. With `just site --local <dir>`, an absolute path, it reads `origin/main` of the clones in that directory instead.

## The otlp4j bench

`/projects/otlp4j/demo/` runs a complete gateway in the page: a filter, a mapper, a tail sampler, span metrics and an exporter with a queue. Only the shop that sends the traces and the backend that takes them are made up. The gateway is unchanged, so its virtual threads block on locks and queues as on a server; [browser rendering](../docs/browser-rendering.md#wait-in-a-thread) explains how Tessera runs them. The bench does not send telemetry anywhere, and the trace of the visitor's own page load stays in the page too.

On the JVM, the same gateway runs in the tests and writes the first state of the page.

## Content

Each project keeps its documentation in its own `docs/` directory; `site/content/sources.yaml` names the projects. The site reads them from Git and shows the commit it read. Posts and the pages of projects without a repository are in `site/content`.
