// What the examples of the helm4j documentation use without declaring it. The site compiles them
// with this file.

import dev.nthings.helm4j.HelmClient;
import dev.nthings.helm4j.errors.HelmException;
import dev.nthings.helm4j.release.Release;
import dev.nthings.helm4j.release.StatusRelease;
import java.nio.file.Path;

class Surroundings {
  HelmClient helm;
  Path chartPath;
  StatusRelease request;

  void use(Release release) {}

  void report(HelmException error) {}
}
