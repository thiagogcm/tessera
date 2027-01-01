package dev.nthings.site.lab.search;

/// Something to find on the site: a section of a page, or a public type.
///
/// @param title its heading or name
/// @param url where it is
/// @param place what it belongs to, such as the page of a section
/// @param text what it says
public record Entry(Kind kind, String title, String url, String place, String text) {

  /// What an entry is. A reader can ask for one kind only.
  public enum Kind {
    DOCS("Documentation", "Documentation"),
    TYPE("Public type", "Public types"),
    POST("Post", "Posts"),
    PAGE("Page", "Pages");

    private final String one;
    private final String many;

    Kind(String one, String many) {
      this.one = one;
      this.many = many;
    }

    public String one() {
      return one;
    }

    public String many() {
      return many;
    }
  }
}
