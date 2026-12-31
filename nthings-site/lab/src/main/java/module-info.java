module dev.nthings.site.lab {
  requires transitive dev.nthings.tessera.browser;
  requires transitive dev.nthings.tessera.compiler;
  requires static transitive org.jspecify;
  requires com.google.protobuf;
  requires dev.nthings.adf4j.markdown;
  requires dev.nthings.otlp4j.codec;
  requires dev.nthings.otlp4j.components;
  requires dev.nthings.otlp4j.proto;
  requires dev.nthings.otlp4j.service;
  requires org.apache.lucene.analysis.common;
  requires org.apache.lucene.core;
  requires org.apache.lucene.queries;
  requires org.graalvm.webimage.api;

  exports dev.nthings.site.design;
  exports dev.nthings.site.lab;
  exports dev.nthings.site.lab.adf;
  exports dev.nthings.site.lab.otlp;
  exports dev.nthings.site.lab.search;
}
