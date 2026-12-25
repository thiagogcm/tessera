package dev.nthings.site.lab.otlp;

import com.google.protobuf.InvalidProtocolBufferException;
import dev.nthings.otlp4j.codec.ExportRequests;
import dev.nthings.otlp4j.codec.WireEncoding;
import dev.nthings.otlp4j.core.component.ComponentContext;
import dev.nthings.otlp4j.core.component.Exporter;
import dev.nthings.otlp4j.core.component.ExporterFactory;
import dev.nthings.otlp4j.core.delivery.QueuedExporter;
import dev.nthings.otlp4j.core.policy.BackoffPolicy;
import dev.nthings.otlp4j.core.policy.BatchPolicy;
import dev.nthings.otlp4j.core.policy.QueuePolicy;
import dev.nthings.otlp4j.core.policy.RedeliveryPolicy;
import dev.nthings.otlp4j.core.result.DeliveryResult;
import dev.nthings.otlp4j.core.signal.Payload;
import dev.nthings.otlp4j.core.signal.Signal;
import dev.nthings.otlp4j.model.SignalData;
import java.time.Duration;

/// The destination of the gateway, behind a queue as it would be behind a network. Every request
/// reaches it as the bytes of OTLP, which it decodes itself. While it is down it refuses them, and
/// the queue delivers them again.
final class Backend implements ExporterFactory {
  /// The sampler hands over up to 4096 spans at once, about 600 KB here. A queue that holds less
  /// than such a batch refuses it for good, and the sampler then gives it up.
  static final long CAPACITY = 1024 * 1024;

  private static final QueuePolicy QUEUE =
      QueuePolicy.defaults()
          .withBatch(BatchPolicy.defaults().withBytes(16 * 1024, 32 * 1024))
          .withCapacityBytes(CAPACITY)
          .withConsumers(2)
          .withRedelivery(
              RedeliveryPolicy.defaults()
                  .withBackoff(
                      BackoffPolicy.defaults()
                          .withDelays(Duration.ofSeconds(1), Duration.ofSeconds(4)))
                  .withoutTimeLimit());

  /// Gets every request, on a thread of the queue.
  interface Listener {
    void refused(Signal<?> signal);

    void received(Signal<?> signal, SignalData data, int bytes);
  }

  private final Listener listener;
  private final Duration latency;
  private volatile boolean up = true;

  Backend(Listener listener, Duration latency) {
    this.listener = listener;
    this.latency = latency;
  }

  boolean up() {
    return up;
  }

  void turn(boolean up) {
    this.up = up;
  }

  @Override
  public String type() {
    return "backend";
  }

  @Override
  public <T extends SignalData> Exporter<T> create(ComponentContext context, Signal<T> signal) {
    var direct = ExporterFactory.ofConsumer(type(), (_, payload) -> take(signal, payload));
    return new QueuedExporter<>(
        direct.create(context, signal), context, signal, QUEUE, ExportRequests.codec(signal));
  }

  private DeliveryResult take(Signal<?> signal, Payload<?> payload)
      throws InterruptedException, InvalidProtocolBufferException {
    var request = ExportRequests.bytes(payload).toByteArray();
    Thread.sleep(latency);
    if (!up) {
      listener.refused(signal);
      return DeliveryResult.retryable("connection refused");
    }
    var received = ExportRequests.decode(signal, request, WireEncoding.PROTOBUF).data();
    listener.received(signal, received, request.length);
    return DeliveryResult.accepted();
  }
}
