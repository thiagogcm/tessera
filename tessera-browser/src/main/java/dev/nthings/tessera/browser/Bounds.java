package dev.nthings.tessera.browser;

/// An element's viewport-aligned border box in CSS pixels, after transforms.
public record Bounds(double left, double top, double width, double height) {}
