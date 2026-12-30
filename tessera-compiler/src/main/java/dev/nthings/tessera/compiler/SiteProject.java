package dev.nthings.tessera.compiler;

import dev.nthings.tessera.site.SiteDefinition;

/// The inputs for compiling and inspecting a site. Give tools a public, no-argument implementation
/// and construct fresh pages in [#definition] so that source tracking sees the authoring calls.
public interface SiteProject {
  SiteDefinition definition();

  default Compiler compiler() {
    return Compiler.forSite();
  }
}
