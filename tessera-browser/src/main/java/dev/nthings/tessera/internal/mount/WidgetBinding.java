package dev.nthings.tessera.internal.mount;

import org.graalvm.webimage.api.JSObject;

/// Widget configuration carried by the linked tree. Only a committed host can create a controller.
public interface WidgetBinding {
  WidgetController create(JSObject node, MountedRoot root);
}
