package dev.nthings.tessera.internal.document;

/// The attributes of a Wasm mount host. `wasm-bootstrap.js` reads them by the same names.
public final class MountAttributes {
  /// Marks a host; the bootstrap module starts every element carrying it.
  public static final String BUNDLE = "data-tessera-bundle";

  /// The view the application mounts in the host.
  public static final String VIEW = "data-tessera-view";

  /// When the host starts, in lowercase. Absent for a host that starts on load.
  public static final String ACTIVATION = "data-tessera-activation";

  /// Marks a button in the fallback that starts its host.
  public static final String START = "data-tessera-start";

  public static final String LAUNCHER = "data-tessera-entry";
  public static final String LAUNCHER_INTEGRITY = "data-tessera-integrity";
  public static final String IMAGE = "data-tessera-image";
  public static final String IMAGE_INTEGRITY = "data-tessera-image-integrity";
  public static final String IMAGE_SIZE = "data-tessera-image-size";

  private MountAttributes() {}
}
