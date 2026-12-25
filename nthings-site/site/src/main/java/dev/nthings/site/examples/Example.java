package dev.nthings.site.examples;

/// A Java example of a documentation.
///
/// @param page the page, as its path in the documentation without `.md`
/// @param line the line of the file on which the code starts, counted from 1
/// @param compiles whether it is meant to compile, and not a list of mistakes that Java rejects
public record Example(String page, int line, String code, boolean compiles) {
  public Example(String page, int line, String code) {
    this(page, line, code, true);
  }
}
