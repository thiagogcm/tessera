package dev.nthings.tessera.css;

/// The CSS text of several images, told apart from one so that [ImageLayer] can refuse it.
record ImageStack(String toCss) implements CssImage {}
