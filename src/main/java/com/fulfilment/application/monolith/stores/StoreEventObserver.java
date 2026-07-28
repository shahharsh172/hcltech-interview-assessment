package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

/**
 * Triggers low-latency delivery of committed durable outbox entries.
 *
 * Observers are bound to {@link TransactionPhase#AFTER_SUCCESS} so the legacy system is
 * only notified once the surrounding transaction has committed. Failures towards the
 * Delivery failures remain persisted for the periodic recovery processor to retry.
 */
@ApplicationScoped
public class StoreEventObserver {

  private static final Logger LOGGER = Logger.getLogger(StoreEventObserver.class.getName());

  @Inject StoreOutboxProcessor outboxProcessor;

  public void onOutboxQueued(
      @Observes(during = TransactionPhase.AFTER_SUCCESS) StoreOutboxQueuedEvent event) {
    try {
      outboxProcessor.process(event.outboxId());
    } catch (RuntimeException e) {
      LOGGER.errorf(e, "Immediate outbox delivery failed for %s; recovery will retry", event.outboxId());
    }
  }
}
