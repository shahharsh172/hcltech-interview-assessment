package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Event;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import java.time.LocalDateTime;
import java.util.UUID;

@ApplicationScoped
public class StoreOutboxService {

  @Inject StoreOutboxRepository repository;
  @Inject Event<StoreOutboxQueuedEvent> queuedEvent;

  @Transactional(TxType.MANDATORY)
  public void enqueue(Store store, StoreEventType eventType) {
    StoreOutboxEntry entry = new StoreOutboxEntry();
    entry.id = UUID.randomUUID().toString();
    entry.storeId = store.id;
    entry.eventType = eventType.name();
    entry.storeName = store.name;
    entry.quantityProductsInStock = store.quantityProductsInStock;
    entry.createdAt = LocalDateTime.now();
    entry.nextAttemptAt = entry.createdAt;
    repository.persist(entry);

    // This signal is deliberately non-durable: it only reduces latency. Recovery polls the
    // durable entry if the process dies after commit and before this observer executes.
    queuedEvent.fire(new StoreOutboxQueuedEvent(entry.id));
  }
}