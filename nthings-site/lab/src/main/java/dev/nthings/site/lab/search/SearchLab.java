package dev.nthings.site.lab.search;

import dev.nthings.site.design.Look;
import dev.nthings.tessera.browser.BrowserEntry;
import dev.nthings.tessera.browser.BrowserRoot;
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
