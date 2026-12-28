package dev.nthings.tessera.core;

/// A portable value backed by a single host [TagElement], such as a [TagElement] itself, a `Button`
/// or an `Image`. Document and live wrappers accept `TagHost` directly so callers do not unpack the
/// underlying tag by hand.
public interface TagHost {

  /// Returns an independently editable tag with the current host configuration and child list.
  /// Existing child objects and [ElementRef] handles keep their identities. Document and live
  /// wrappers call this once when wrapped, so bind references before wrapping.
  ///
  /// Implementations backed by a stored tag can return [TagElement#copy()] of that tag.
  TagElement toTagElement();
}
