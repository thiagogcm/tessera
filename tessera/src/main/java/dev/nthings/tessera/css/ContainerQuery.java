package dev.nthings.tessera.css;

/// A condition on an ancestor container, from a [Container]: the `@container` prelude that opens
/// the nested rule, such as `@container card (inline-size >= 28rem)`.
record ContainerQuery(String prelude) implements Condition.Query {}
