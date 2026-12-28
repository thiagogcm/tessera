# Working in Tessera

Run commands from the repository root with JDK 25, Bash and Just. Use `just doctor` to check tooling.

## Find a working call

- Run `just api` for the task list. Try `just api "link two pages"` or `just api "form validation"`. Each result includes imports, a source file and a command to check it.
- Look up an exact signature with `just api Button.styles`. Quote wildcards, as in `just api 'Button.st*'`, `just api 'Button.*'` or `just api '*.scopeStyles'`. Qualify ambiguous types with their owner, as in `Dropdown.Item`.
- Paste a diagnostic into `just api '[duplicate-id]'` or list codes with `just api rules`. These work even when compilation fails. For Java type errors, `just check-example rejected` shows invalid calls and replacements.

## Choose the module

- Keep portable elements, components and styles in `tessera`. Use exported types in consumer examples. Prefer typed component parts for styling.
- Use `tessera-compiler` for static documents, pages and sites. Compile linked pages together. Markdown ingestion lives in `tessera-markdown`.
- Use `tessera-browser` for live Java callbacks. Compare `just api menu` for native commands with `just api counter` for state updates.

## Check a change

- Run the matching [example](examples/README.md) first. `just check-example static` and `just check-example counter` run consumers on both the classpath and module path. Run `bash examples/test-api.sh` after changing lookup behavior.
- Use `just test` for unit tests and `just verify` for the JVM gate including Chromium and Firefox. For Web Image changes use `just wasm-verify` with Oracle GraalVM and Binaryen.
- Migrate callers, tests and docs together when changing public APIs. Omit compatibility shims. Use Conventional Commits and mark breaking changes with `!`.
