package dev.nthings.site.examples;

/// A Java example of a documentation.
///
/// @param page the page, as its path in the documentation without `.md`
/// @param line the line of the file on which the code starts, counted from 1
public record Example(String page, int line, String code) {}
