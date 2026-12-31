package dev.nthings.site.lab.search;

import module dev.nthings.tessera.browser;
import module java.base;

import dev.nthings.site.design.Look;

/// The entry point of the browser image with Lucene.
public final class SearchLab {
  private SearchLab() {}

  public static void main(String[] args) {
    BrowserEntry.start(
        args,
        Map.of(
            SearchBench.VIEW,
            host -> BrowserRoot.mount(host, new SearchBench().view(), Look.theme())));
  }
}
