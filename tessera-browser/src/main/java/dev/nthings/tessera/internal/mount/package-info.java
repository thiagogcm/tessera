/// The runtime behind `browser.BrowserRoot`. [MountedRoot] schedules render turns and owns a host
/// element, a package-private reconciler patches the DOM from each linked tree and its
/// [LiveBehavior] payloads, [Lifetime] owns the browser work that ends with a root or an effect,
/// and [WidgetController] is the contract of the stateful widgets a tree can carry.
@NullMarked
package dev.nthings.tessera.internal.mount;

import org.jspecify.annotations.NullMarked;
