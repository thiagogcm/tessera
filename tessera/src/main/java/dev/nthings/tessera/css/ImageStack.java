package dev.nthings.tessera.css;

/// The CSS text of several images, told apart from the text of one.
record ImageStack(String toCss) implements CssImage {}
