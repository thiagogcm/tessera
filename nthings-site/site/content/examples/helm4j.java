// What the examples of the helm4j documentation use without declaring it. The site compiles them
// with this file.

import dev.nthings.helm4j.ClusterConnection;
import dev.nthings.helm4j.Credentials;
import dev.nthings.helm4j.HelmClient;
import dev.nthings.helm4j.HelmException;
import dev.nthings.helm4j.ReleaseStorage;
import dev.nthings.helm4j.chart.Chart;
import dev.nthings.helm4j.chart.Values;
import dev.nthings.helm4j.release.DeployOptions;
import dev.nthings.helm4j.release.Release;
import dev.nthings.helm4j.release.Releases;
import java.nio.file.Path;
import java.time.Duration;
import java.util.Map;
import java.util.function.Consumer;

class Surroundings {
  HelmClient helm;
  Releases apps;
  Chart chart;
  Chart web;
  Chart api;
  Path directory;
  Path target;

  String url;
  String token;
  String certificateAuthority;
  String overrides;

  void warn(String repository, Object failure) {}

  void report(Release release) {}

  void retryLater() {}
}
