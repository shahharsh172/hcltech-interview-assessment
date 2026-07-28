package com.fulfilment.application.monolith.stores;

/** In-process wake-up signal; the corresponding durable event is stored in the outbox table. */
public record StoreOutboxQueuedEvent(String outboxId) {}