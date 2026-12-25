// What the examples of the otlp4j documentation use without declaring it. The site compiles them
// with this file. A page that means something else by a name has its own class, named after it.

import dev.nthings.otlp4j.core.consumer.TelemetryInput;
import dev.nthings.otlp4j.model.InstrumentationScope;
import dev.nthings.otlp4j.model.MetricsData;
import dev.nthings.otlp4j.model.Resource;
import dev.nthings.otlp4j.model.TracesData;
import dev.nthings.otlp4j.service.ExporterHandle;
import dev.nthings.otlp4j.service.GatewayBuilder;
import dev.nthings.otlp4j.service.Pipeline;
import dev.nthings.otlp4j.service.ReceiverHandle;
import io.opentelemetry.api.OpenTelemetry;
import java.time.Duration;
import org.slf4j.Logger;

class Surroundings {
  GatewayBuilder gateway;
  ReceiverHandle receiver;
  ExporterHandle backend;
  ExporterHandle frankfurt;
  ExporterHandle oregon;

  Pipeline<TracesData> pipeline;
  Pipeline<TracesData> traces;
  TracesData batch;
  Resource resource;
  InstrumentationScope scope;
  TelemetryInput<MetricsData> metricsInput;

  OpenTelemetry openTelemetry;
  Logger log;

  void retryLater(TracesData batch, Duration delay) {}
}

class Model extends Surroundings {
  TracesData traces;
}
