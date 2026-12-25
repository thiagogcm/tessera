# Experiment report: reconstruct an Open Finance Confluence tree from ADF

## What Tessera is

Tessera is a Java 25 library that compiles typed HTML/CSS components into static sites. It is not an Atlassian client. In this repository, **ADF** is not a Tessera document model. The only ADF mention is a sample dynamic route in `docs/sites.md` (`/api/confluence-adf.json`). The public Open Finance pages store bodies as **Atlassian Document Format**, which matches that hint.

Tessera has Markdown, tables, callouts, images, and a site compiler. It has no ADF fetch, parse, or render tools, so this experiment adds a small fetcher and renderer on the branch.

## Install

The checkout started on OpenJDK 21. Tessera requires JDK 25, and `just` was missing.

```sh
curl -fsSL -o /tmp/jdk25.tar.gz \
  "https://api.adoptium.net/v3/binary/latest/25/ga/linux/x64/jdk/hotspot/normal/eclipse"
sudo tar -xzf /tmp/jdk25.tar.gz -C /opt
curl -fsSL -o /tmp/just.tar.gz \
  "https://github.com/casey/just/releases/download/1.46.0/just-1.46.0-x86_64-unknown-linux-musl.tar.gz"
export JAVA_HOME=/opt/jdk-25
export PATH="$JAVA_HOME/bin:$PATH"
just build
just guide
```

`just build` packaged the four default modules. `just guide` wrote `target/guide`, and `http://127.0.0.1:8081/` returned HTTP 200.

## Cloned tree

| Field | Value |
| --- | --- |
| Space | OF, [overview](https://openfinancebrasil.atlassian.net/wiki/spaces/OF/overview) |
| Root | Especificações por domínio, id `1215135767` |
| Root URL | https://openfinancebrasil.atlassian.net/wiki/spaces/OF/pages/1215135767 |
| Pages | 76 |
| Depth | 0–3 |
| ADF node types seen | paragraph, heading, table, lists, inlineCard, mediaInline, mediaSingle, panel, extension (`children`, `toc`) |

The Confluence descendants endpoint stopped at depth 2 (50 pages). Walking `/pages/{id}/children` found 26 more depth-3 pages, including the product-specific additionalInfo and validation pages.

## Method

1. Fetch each page ADF from `/wiki/api/v2/pages/{id}?body-format=atlas_doc_format`.
2. Record parent/child links from the public children API. ADF bodies do not contain the tree.
3. Map ADF media ids to public attachments and download the files. ADF stores media ids, not bytes.
4. Render ADF nodes with Tessera elements and compile a static site.
5. Compare reconstructed HTML with the source ADF text and structure.

Page bodies were rebuilt from ADF. Titles, parent ids, child lists, and attachment binaries came from public Confluence metadata because those values are not in the ADF document.

## Fidelity

Across 76 pages:

- ADF word coverage in the reconstructed HTML: **100%**
- Heading text match: **156 / 156**
- Table count match: **76 / 76** pages
- Image count match: **76 / 76** pages
- Unknown ADF node types: **0**
- Missing media files: **0**
- SequenceMatcher token ratio: **0.72** mean. The reconstructed pages add breadcrumbs, a title line, child lists, and resolved inline-card titles, so token order is longer than the ADF text even when every ADF word is present.

What matched:

- Headings, paragraphs, bold/italic/code/underline, text color, lists, hard breaks
- Tables, including header cells and background colors
- Inline cards rewritten to local routes when the target is in the tree
- Panels rendered as Tessera callouts
- Media files resolved from ADF media ids
- Children macros expanded to the nested child pages
- TOC macro expanded from headings in the same ADF

What was lost or changed:

- **Heading levels.** 23 ADF headings jumped by more than one level (typically `h1` then `h3`). Tessera reports `heading-level-skip`, so those headings were emitted one level higher. The text stayed; the outline level did not.
- **Inline card labels.** ADF inline cards store only a URL. Visible titles were filled from page metadata for in-tree pages, or from the URL otherwise.
- **Children and TOC macros.** ADF stores the macro stub, not the expanded list. Children came from the tree walk; TOC came from headings in the same ADF.
- **Confluence chrome.** Author byline, “Updated” date, reactions, and the Confluence sidebar are not in the ADF body.
- **Inline media size.** ADF stores intrinsic pixel sizes (often 512×512). The renderer keeps those attributes and caps inline display size so icons stay usable.
- **Page title heading.** Confluence shows the title outside the ADF body. The clone prints the title as a strong paragraph so an extra `h1` does not create heading-level skips.

## Artifacts

- `experiments/open-finance-adf/fetch.py`
- `experiments/open-finance-adf/src/Json.java`
- `experiments/open-finance-adf/src/Reconstruct.java`
- `experiments/open-finance-adf/reconstruct.sh`
- `experiments/open-finance-adf/compare.py`
- `experiments/open-finance-adf/fixtures/` — tree, ADF JSON, attachments index, media files
- `experiments/open-finance-adf/comparison.json`
- `experiments/open-finance-adf/reconstruct-stats.json`
- Generated site (not committed): `experiments/open-finance-adf/out/site`

## Blockers to a fuller clone

- Tessera cannot emit skipped heading levels, so some ADF `h3` headings became `h2`.
- ADF does not include page titles, parent/child edges, inline-card titles, or media bytes.
- The public descendants API omitted depth-3 pages; a children walk was required.
- No credentials were used. Only public pages were fetched.
- This experiment does not clone the rest of space OF, only the “Especificações por domínio” tree.
