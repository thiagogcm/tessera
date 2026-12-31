module dev.nthings.tessera.compiler {
  requires transitive dev.nthings.tessera;
  requires static transitive com.google.errorprone.annotations;
  requires static transitive org.jspecify;
  requires static java.desktop;
  requires jdk.httpserver;
  requires owasp.encoder;

  exports dev.nthings.tessera.asset;
  exports dev.nthings.tessera.compiler;
  exports dev.nthings.tessera.document;
  exports dev.nthings.tessera.document.components;
  exports dev.nthings.tessera.image;
  exports dev.nthings.tessera.inspect;
  exports dev.nthings.tessera.page;
  exports dev.nthings.tessera.publish;
  exports dev.nthings.tessera.site;
  exports dev.nthings.tessera.webimage;
}
