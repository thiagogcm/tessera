/// Typed browser events: the [Events] keys that `LiveElement.on` binds, the [EventOption]s of a
/// listener, and the [BrowserEvent] contracts its handler receives. The contracts are plain
/// interfaces without a DOM dependency, so a test can call a handler with its own event.
@NullMarked
package dev.nthings.tessera.browser.event;

import org.jspecify.annotations.NullMarked;
