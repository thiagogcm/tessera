/// The JavaScript bridge of the browser runtime, whose native methods are its only access to the
/// DOM: `Dom` for mounting, services and form state, `WidgetDom` for the built-in widgets, and
/// `NativeEvent`, the object behind every `browser.event` contract.
@NullMarked
package dev.nthings.tessera.internal.dom;

import org.jspecify.annotations.NullMarked;
