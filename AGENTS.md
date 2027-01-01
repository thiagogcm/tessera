# Working in Tessera

Use JDK 25 and the Maven wrapper from the repository root. Run `./mvnw -v` to check the selected JDK and Maven version. Use `tessera doctor` to check the installed CLI.

## Find a working call

Use `tessera --json schema` for commands, arguments and effects. If the CLI is missing or you changed the library, run `./mvnw -Pcli -pl tessera-cli -am package -DskipTests` and add `$PWD/tessera-cli/target/tessera/bin` to PATH. The index belongs to the installed build. The ZIP includes `skills/tessera/SKILL.md` and a command reference. Use `tessera skill` to read the instructions without installing them. See [CLI](docs/cli.md).

- Run `tessera api` for the task list. Try `tessera api "link two pages"` or `tessera api "form validation"`. A task match gives guidance and follow-up commands. Use `tessera examples show NAME` for source.
- Look up an exact signature with `tessera api Button.styles`. Quote wildcards, as in `tessera api 'Button.st*'`, `tessera api 'Button.*'` or `tessera api '*.scopeStyles'`. Qualify ambiguous types with their owner, as in `Dropdown.Item`.
- Paste a diagnostic into `tessera diagnose '[duplicate-id]'` or list codes with `tessera diagnose`. These work even when compilation fails. For Java type errors, `tessera examples show rejected` shows invalid calls and replacements.

## Write short Java

- Start a source file with `import module dev.nthings.tessera.compiler;`, or `.browser` for live views, then `import static dev.nthings.tessera.core.Elements.*;` and `import static dev.nthings.tessera.css.CssLength.*;`. Add `import module java.base;` for collections and paths. See [Import the API](docs/getting-started.md#import-the-api) for names that need a longer form.
- Pass any content to any parent, put `onClick` on the element, and let `SiteDefinition.withLayout` frame the pages. `tessera examples show guide` has all of a small site.

## Choose the module

- Keep portable elements, components and styles in `tessera`. Use exported types in consumer examples. Prefer typed component parts for styling.
- Use `tessera-compiler` for static documents, pages and sites. Compile linked pages together. Markdown ingestion lives in `tessera-markdown`.
- Use `tessera-browser` for live Java callbacks. Compare `tessera api menu` for native commands with `tessera api counter` for state updates.

## Check a change

- Run the matching [example](examples/README.md) first. `tessera examples check static` and `tessera examples check counter` run consumers on both the classpath and module path. Run `./mvnw -Pcli -pl tessera-cli -am verify` after changing discovery or packaging.
- Use `tessera guide` to try publication offline. Use `tessera build` for a trusted application. Both replace previous generated output in their dedicated directory. For a live preview use `tessera --json serve --port 0` and read the first event for the URL.
- On a trusted site, use `tessera routes`, `tessera explain /overlays/` and `tessera styles /forms/ --token --control-font-size`. These run Maven and project code. Add `--resolve` to permit Maven dependency resolution.
- To inspect the exact release, run `tessera --json build --sizes`. For source evidence, run `tessera --json prepare`. Pass `data.snapshot.id` to `inspect --snapshot ID` or `serve --snapshot ID` with the same project and target.
- For ordered interactions use `tessera --json api journey`. Validate a JSON plan with `tessera --json journey / --snapshot ID --plan FILE`. Review the actions before passing `--run`. Recovery validates without replaying side effects. Screenshots are opt-in and may contain private data.
- Compare computed CSS with `tessera inspect /navigation/ --selector '[role=tab][aria-selected=true]' --property font-weight --width 390 --width 1440`. This executes the page in a local browser. Install the requested engine explicitly with `tessera browsers install chromium`.
- Use `./mvnw test` for unit tests and `./mvnw -Pcli clean verify` for the JVM gate including Chromium and Firefox. For Web Image changes use `./mvnw -Pwasm -pl tessera-browser-showcase -am verify` with Oracle GraalVM and Binaryen.
- Migrate callers, tests and docs together when changing public APIs. Omit compatibility shims. Use Conventional Commits and mark breaking changes with `!`.
