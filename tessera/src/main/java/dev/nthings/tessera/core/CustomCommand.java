package dev.nthings.tessera.core;

import dev.nthings.tessera.internal.foundation.Identifiers;
import java.util.Map;

/// Custom invoker command `--<namespace>-<name>`, created by [Command#custom].
record CustomCommand(String namespace, String name, Map<String, String> payload)
    implements Command {

  CustomCommand {
    namespace = Identifiers.sanitize(namespace);
    name = Identifiers.sanitize(name);
    payload.keySet().forEach(Attributes::requireGeneric);
    payload = Map.copyOf(payload);
  }

  @Override
  public String wireValue() {
    return "--" + namespace + "-" + name;
  }
}
