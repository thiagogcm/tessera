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
import dev.nthings.otlp4j.model.Resource;
import dev.nthings.otlp4j.model.SignalData;
import dev.nthings.otlp4j.model.TracesData;
import java.time.Duration;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;

/// The destination of the gateway, behind a queue as it would be behind a network. Every request
/// reaches it as the bytes of OTLP, which it decodes itself. While it is down it refuses them, and
/// the queue delivers them again.
final class Backend implements ExporterFactory {
  /// Small enough to fill up while somebody watches. What does not fit waits in the sampler.
  static final long CAPACITY = 256 * 1024;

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

    void received(SignalData data);
  }

  private final Listener listener;
  private final Duration latency;

  enum Mode {
    UP,
    DELAY_PAYMENT,
    DOWN
  }

  private final ReentrantLock lock = new ReentrantLock();
  private final Condition restored = lock.newCondition();
  private volatile Mode mode = Mode.UP;

  Backend(Listener listener, Duration latency) {
    this.listener = listener;
    this.latency = latency;
  }

  Mode mode() {
    return mode;
  }

  void set(Mode mode) {
    lock.lock();
    try {
      this.mode = mode;
      if (mode == Mode.UP) restored.signalAll();
    } finally {
      lock.unlock();
    }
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
    Thread.sleep(latency);
    var availability = mode;
    if (availability == Mode.DOWN) {
      listener.refused(signal);
      return DeliveryResult.retryable("connection refused");
    }
    if (availability == Mode.DELAY_PAYMENT && payload.data() instanceof TracesData traces) {
      var delayed = traces.filterResources(Backend::payment);
      if (!delayed.isEmpty()) {
        var ready = traces.filterResources(resource -> !payment(resource));
        if (!ready.isEmpty()) deliver(Payload.of(ready));
        // The worker still owns the batch. Retrying it after a partial send would replay
        // the other services. Wait here, outside the station lock, for just the second request.
        lock.lockInterruptibly();
        try {
          while (mode != Mode.UP) restored.await();
        } finally {
          lock.unlock();
        }
        deliver(Payload.of(delayed));
        return DeliveryResult.accepted();
      }
    }
    deliver(payload);
    return DeliveryResult.accepted();
  }

  private static boolean payment(Resource resource) {
    return "payment".equals(resource.attributes().getString("service.name"));
  }

  private void deliver(Payload<?> payload) throws InvalidProtocolBufferException {
    var request = ExportRequests.bytes(payload).toByteArray();
    listener.received(
        ExportRequests.decode(payload.signal(), request, WireEncoding.PROTOBUF).data());
  }
}
