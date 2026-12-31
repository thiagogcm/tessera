package dev.nthings.tessera.internal.site;

import dev.nthings.tessera.site.SiteRoute;
import java.util.function.Predicate;

/// What a site compilation records besides the site.
///
/// - `traced`: the routes whose style declarations are reported. Their pages are laid out on the
///   calling thread, which holds the declaration history.
/// - `sizes`: whether to measure the published bytes
public record Evidence(Predicate<SiteRoute> traced, boolean sizes) {
  public static final Evidence NONE = new Evidence(_ -> false, false);
}
