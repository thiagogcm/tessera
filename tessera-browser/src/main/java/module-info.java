module dev.nthings.tessera.browser {
  requires transitive dev.nthings.tessera;
  requires static transitive org.jspecify;
  requires org.graalvm.webimage.api;
  requires static org.graalvm.nativeimage;

  exports dev.nthings.tessera.browser;
  exports dev.nthings.tessera.browser.event;
  exports dev.nthings.tessera.browser.visualization;
}
