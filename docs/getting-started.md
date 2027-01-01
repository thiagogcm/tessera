# Getting started

Build a two-page site, preview it over HTTP, and add Tessera to your own Maven application. Use **JDK 25** and the [installed Tessera CLI](cli.md#install).

## Run the included example

Run these commands from any working directory.

```sh
tessera guide
jwebserver -b 127.0.0.1 -d target/guide -p 8081
```

Open `http://localhost:8081/`. Follow the installation link, then open search, type `publishing`, and press Enter to jump to the matching section. The example uses a custom theme, a scoped component, an SVG asset, a table of contents, and client-side search.

The CLI uses the bundled [Guide.java](../examples/static/example/Guide.java) and the packaged libraries. No project or network connection is required. Run `tessera examples show guide` to read the complete program or `tessera examples check guide` to run it on both Java paths.

## Add Tessera to a Maven project

Tessera is not on Maven Central yet. From the repository root, install the static compiler and the portable component library in your local Maven repository:

```sh
./mvnw install -DskipTests -pl tessera-compiler -am
```

Then add the compiler dependency and Java settings to your application's `pom.xml`:

```xml
<properties>
    <maven.compiler.release>25</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
</properties>

<dependencies>
    <dependency>
        <groupId>dev.nthings</groupId>
        <artifactId>tessera-compiler</artifactId>
        <version>1.0.0-SNAPSHOT</version>
    </dependency>
</dependencies>

<build>
    <plugins>
        <plugin>
            <groupId>org.apache.maven.plugins</groupId>
            <artifactId>maven-compiler-plugin</artifactId>
            <version>3.16.0</version>
        </plugin>
    </plugins>
</build>
```

Declare the module in `src/main/java/module-info.java`, so that a source file can import all of Tessera in one line:

```java
module mysite {
  requires dev.nthings.tessera.compiler;
}
```

Every class of a module belongs to a named package. For portable component libraries that do not compile pages or sites, depend on `dev.nthings:tessera` and require `dev.nthings.tessera` instead.

### Import the API

The Java snippets in this documentation assume these imports:

```java
import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;
import static dev.nthings.tessera.css.CssLength.*;
```

Import the module that holds what the file uses. Each one brings in the portable library:

| Module | Adds |
| --- | --- |
| `dev.nthings.tessera` | Elements, components, styles and charts |
| `dev.nthings.tessera.compiler` | Documents, pages, sites, assets and publication |
| `dev.nthings.tessera.markdown` | The compiler and [Markdown](markdown.md) |
| `dev.nthings.tessera.browser` | [Live views](browser-rendering.md) in WebAssembly |

Three cases need a longer form:

- **A class with a `main` method**: Java then ignores the imported `main`, so write `Elements.main(...)`. The same applies to any method you name after an element, such as `header`.
- **`Attributes`, `Condition` and `Field`**: `java.base` has types with these names too. Import the one you need by its full name.
- **A project without `module-info.java`**: Maven puts its libraries on the class path, where `import module` finds only the JDK. Import each Tessera type by name.

## Build your first site

Save this class as `src/main/java/mysite/BuildSite.java`:

```java
package mysite;

import module java.base;
import module dev.nthings.tessera.compiler;

import static dev.nthings.tessera.core.Elements.*;

public class BuildSite {
  public static void main(String[] args) {
    var site =
        SiteDefinition.of(
            SiteRoute.of(
                "/", "Home", Elements.main(h1("Home"), a("/guide/", "Read the guide"))),
            SiteRoute.of(
                "/guide",
                "Guide",
                Elements.main(h1("Guide"), p("Upload the generated files to a static host."))));

    SiteWriter.writeToDirectory(Compiler.forSite().compile(site), Path.of("target/site"));
  }
}
```

Compile and run the generator from your application root:

```sh
mvn compile org.codehaus.mojo:exec-maven-plugin:3.7.0:java -Dexec.mainClass=mysite.BuildSite
```

You can also run `BuildSite` from your IDE. Compilation validates both pages and their local links before `SiteWriter` creates any output files.

## Preview and publish

Serve the generated directory over HTTP:

```sh
jwebserver -b 127.0.0.1 -d target/site -p 8082
```

Open `http://localhost:8082/` and follow the link to the guide page. The output directory contains:

| File                            | Purpose                                   |
| ------------------------------- | ----------------------------------------- |
| `index.html`                    | Home page                                 |
| `guide/index.html`              | Guide page                                |
| `assets/styles/main-<hash>.css` | Shared, content-hashed stylesheet         |
| `search-index.json`             | Page and section search text and metadata |
| `_headers`                      | Response header rules for static hosts    |
| `.tessera-site`                 | Lets the next build replace the directory |

Upload the entire output directory to your static host. These examples assume hosting at the origin root; enable directory indexes and redirect `/guide` to `/guide/` so relative URLs resolve consistently. See [Sites](sites.md#publish-and-preview) for preview server APIs and hosting details.

## Next steps

- Compose reusable UI with [Components](components.md) and [Tables](tables.md).
- Add static outlines, footnotes, and scripts with [Documents](documents.md).
- Customize design tokens, layouts, and motion with [Styling](styling.md).
- Inspect compiler errors and trace elements with [Diagnostics](diagnostics.md).
