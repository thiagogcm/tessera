package dev.nthings.tessera.site;

import dev.nthings.tessera.compiler.Compiler;

/// The inputs for compiling and inspecting a site. Give tools a public, no-argument implementation
/// and construct fresh pages in [#definition] so that source tracking sees the authoring calls.
public interface SiteProject {
  SiteDefinition definition();

  default Compiler compiler() {
    return Compiler.forSite();
  }
}
