package dev.nthings.tessera.css;

/// A row or column template. Use [TrackList] for positional tracks, auto-fit or subgrid, and
/// [NamedTracks] to place items relative to named boundaries.
public sealed interface GridTracks extends CssValue permits TrackList, NamedTracks {}
