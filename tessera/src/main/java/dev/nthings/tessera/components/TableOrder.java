package dev.nthings.tessera.components;

import dev.nthings.tessera.core.AriaSort;

/// A requested order on one sortable column. Keep this value in application state or reconstruct it
/// from a URL. A [TableColumns] definition checks the key when rendering a table.
public record TableOrder(String key, AriaSort direction) {
  public TableOrder {
    if (key.isBlank()) {
      throw new IllegalArgumentException("A sortable column needs a nonblank key");
    }
    if (direction != AriaSort.ASCENDING && direction != AriaSort.DESCENDING) {
      throw new IllegalArgumentException("Expected ascending or descending table order");
    }
  }
}
