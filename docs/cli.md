# Tessera CLI

Use the CLI to find an example, resolve a Java member or understand a diagnostic. The installed tool reads the API index and Java sources bundled with it. It works in an empty directory or a broken Maven checkout and needs no network, Git, Maven, Just or browser at run time.

## Install

Use a full JDK 25. Extract `tessera.zip` from the CI artifact into its own directory and put its `bin` directory on PATH. Keep the adjacent `lib` and `examples` directories. Use `tessera.cmd` on Windows. To build from this checkout instead, run

```sh
./mvnw -Pcli -pl tessera-cli -am package -DskipTests
export PATH="$PWD/tessera-cli/target/tessera/bin:$PATH"
tessera doctor
tessera version
```

The CLI profile compiles the browser library for symbol indexing. It does not build a Web Image. Repackage after library or example edits. Source links use the packaging checkout's HEAD, or main for a source archive without Git. Local edits appear in the index but only committed changes appear at the links.

## Find a working call

```sh
tessera api 'live dashboard'
tessera examples list
tessera examples show monitor
tessera api 'Button.st*'
tessera api '*.scopeStyles'
tessera diagnose '[image-dimensions] page "Gallery" > <img>'
```

Use `tessera api Item` to see possible owners. Choose the owner you imported, then ask for `Dropdown.Item` or `SearchPalette.Item`. A type returns member names. Append `.*` for signatures. Follow `--offset` for the next page. Queries are case-sensitive for Java names. Task phrases use ranked keywords. See the [example guide](../examples/README.md) for more tasks.

Use `tessera --help` or help on a subcommand. To print a static completion script run `tessera completion bash` with your shell of choice. Supported shells are Bash, Zsh, Fish and PowerShell (`pwsh`). Review the output before installing it.

## Verify an example

```sh
tessera examples check monitor
tessera examples check static
tessera examples check live
tessera examples check inspect --output "inspect example.html"
```

Checks compile the shipped source with annotation processing off and execute it with assertions on, first on the classpath and then on the module path. Static and live checks use different libraries. Neither reads or executes the caller's project. The working directory is temporary. Only an explicit `--output` on the Inspect example writes a persistent file. Choose an unused path. Open the HTML and switch tabs to compare authored and computed styles.

Use `tessera examples show rejected` for a guide to common type errors. A JVM check verifies live view construction. Use the [Web Image suite](browser-rendering.md) for browser interaction.

## Agent use

```sh
tessera --json schema
tessera --json api 'brush zoom'
tessera --json diagnose '[duplicate-id]'
tessera skill
```

Put `--json` before the command. Read a single UTF-8 JSON document on stdout, including on a usage error. Use `v` for the response format, `version` for the library release and `revision` for the source snapshot. Read `data` and optional follow-ups in `next` on success. On failure read `error.code`, `error.message` and `error.next`. Each suggestion is a complete argument array. Pass the chosen array directly to a process API. The CLI never expands argument files.

| Exit | Meaning |
| --- | --- |
| 0 | Success |
| 1 | Unexpected failure |
| 2 | Invalid command or arguments |
| 3 | Missing or ambiguous lookup target |
| 4 | A requested check failed |

Use `tessera skill` to generate a Markdown skill with the command reference and recovery workflow. The command only prints the document. The public schema and completion scripts use the same Aesh declarations.

## Maintain the catalog

Edit [rules.json](../tessera-cli/src/main/resources/rules.json), repackage and run `tessera diagnose > docs/rules.md` to refresh the [rule reference](rules.md). The offline reader uses the structured records directly. The Java indexer uses javac on the four library modules to resolve inherited signatures and public, unqualified exports. Run `./mvnw -Pcli -pl tessera-cli -am verify` to exercise the installed commands.
