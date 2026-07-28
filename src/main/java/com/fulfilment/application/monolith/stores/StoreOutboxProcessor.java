package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import java.time.LocalDateTime;
import org.jboss.logging.Logger;

@ApplicationScoped
public class StoreOutboxProcessor {

  private static final Logger LOGGER = Logger.getLogger(StoreOutboxProcessor.class);
  private static final int BATCH_SIZE = 20;

  @Inject StoreOutboxRepository repository;
  @Inject LegacyStoreManagerGateway legacyGateway;

  @Transactional(TxType.REQUIRES_NEW)
  public void process(String outboxId) {
    deliver(repository.findByIdForUpdate(outboxId));
  }

  @Transactional(TxType.REQUIRES_NEW)
  public void processPending() {
    for (String id : repository.findDueIds(LocalDateTime.now(), BATCH_SIZE)) {
      deliver(repository.findByIdForUpdate(id));
    }
  }

  private void deliver(StoreOutboxEntry entry) {
    if (entry == null || entry.processedAt != null || entry.nextAttemptAt.isAfter(LocalDateTime.now())) {
      return;
    }

    Store snapshot = new Store();
    snapshot.id = entry.storeId;
    snapshot.name = entry.storeName;
    snapshot.quantityProductsInStock = entry.quantityProductsInStock;

    try {
      switch (StoreEventType.valueOf(entry.eventType)) {
        case CREATED -> legacyGateway.createStoreOnLegacySystem(snapshot);
        case UPDATED -> legacyGateway.updateStoreOnLegacySystem(snapshot);
        case DELETED -> legacyGateway.deleteStoreOnLegacySystem(snapshot);
      }
      entry.processedAt = LocalDateTime.now();
      entry.lastError = null;
    } catch (RuntimeException failure) {
      entry.attempts++;
      long retryDelaySeconds = Math.min(300, 1L << Math.min(entry.attempts, 8));
      entry.nextAttemptAt = LocalDateTime.now().plusSeconds(retryDelaySeconds);
      String message = failure.getMessage() == null ? failure.getClass().getName() : failure.getMessage();
      entry.lastError = message.substring(0, Math.min(message.length(), 1000));
      LOGGER.errorf(failure, "Legacy delivery failed for outbox event %s; retry scheduled", entry.id);
    }
  }
}