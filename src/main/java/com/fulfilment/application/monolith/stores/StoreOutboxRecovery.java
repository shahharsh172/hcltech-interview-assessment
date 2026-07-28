package com.fulfilment.application.monolith.stores;

import io.quarkus.runtime.ShutdownEvent;
import io.quarkus.runtime.StartupEvent;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.inject.Inject;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import org.eclipse.microprofile.config.inject.ConfigProperty;
import org.jboss.logging.Logger;

@ApplicationScoped
public class StoreOutboxRecovery {

  private static final Logger LOGGER = Logger.getLogger(StoreOutboxRecovery.class);

  @Inject StoreOutboxProcessor processor;
  @ConfigProperty(name = "fulfilment.outbox.poll-interval-seconds", defaultValue = "5")
  long pollIntervalSeconds;

  private ScheduledExecutorService executor;

  void start(@Observes StartupEvent ignored) {
    executor =
        Executors.newSingleThreadScheduledExecutor(
            task -> {
              Thread thread = new Thread(task, "store-outbox-recovery");
              thread.setDaemon(true);
              return thread;
            });
    executor.scheduleWithFixedDelay(
        this::recoverSafely, pollIntervalSeconds, pollIntervalSeconds, TimeUnit.SECONDS);
  }

  void stop(@Observes ShutdownEvent ignored) {
    if (executor != null) {
      executor.shutdownNow();
    }
  }

  private void recoverSafely() {
    try {
      processor.processPending();
    } catch (RuntimeException failure) {
      LOGGER.error("Failed to poll the store outbox; the next poll will retry", failure);
    }
  }
}