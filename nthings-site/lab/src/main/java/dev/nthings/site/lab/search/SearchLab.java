package dev.nthings.site.lab.search;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.wasm.BrowserEntry;
import dev.nthings.tessera.wasm.BrowserRoot;
import java.util.Map;

/// The entry point of the browser image with Lucene.
public final class SearchLab {
  private SearchLab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            SearchBench.VIEW,
            host -> BrowserRoot.mount(host, new SearchBench(null)::view, Look.theme())));
  }
}
