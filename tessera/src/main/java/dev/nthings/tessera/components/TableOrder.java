package dev.nthings.tessera.components;

/// A requested order on one sortable column, ascending unless `descending`. Keep this value in
/// application state or reconstruct it from a URL. A [TableColumns] definition checks the key when
/// rendering a table.
public record TableOrder(String key, boolean descending) {
  public TableOrder {
    if (key.isBlank()) {
      throw new IllegalArgumentException("A sortable column needs a nonblank key");
    }
  }
}
