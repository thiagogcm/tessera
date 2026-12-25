# Open Finance ADF clone experiment

This experiment rebuilds a public Open Finance Brasil Confluence tree with Tessera, using each page body from Atlassian Document Format (ADF).

Tessera itself has no ADF parser. The only ADF mention in the library docs is a sample dynamic route, `/api/confluence-adf.json`. This folder is a standalone experiment: it does not change the published Tessera modules.

## What was cloned

- Space: [OF](https://openfinancebrasil.atlassian.net/wiki/spaces/OF/overview)
- Root: [Especificações por domínio](https://openfinancebrasil.atlassian.net/wiki/spaces/OF/pages/1215135767)
- Pages: 76, nested to depth 3

## Rebuild

From the repository root, with JDK 25:

```sh
python3 experiments/open-finance-adf/fetch.py
experiments/open-finance-adf/reconstruct.sh
python3 experiments/open-finance-adf/compare.py
python3 -m http.server 8090 --directory experiments/open-finance-adf/out/site
```

`fetch.py` uses only anonymous public Confluence REST endpoints. `reconstruct.sh` compiles `src/` against the local Tessera jars and writes a static site to `out/site`.

See [REPORT.md](REPORT.md) for fidelity results.
