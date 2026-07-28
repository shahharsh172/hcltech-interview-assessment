package com.fulfilment.application.monolith.stores;

import io.quarkus.test.junit.QuarkusTest;
import io.quarkus.test.junit.mockito.InjectMock;
import jakarta.inject.Inject;
import jakarta.transaction.Transactional;
import jakarta.transaction.Transactional.TxType;
import java.time.LocalDateTime;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.junit.jupiter.api.Assertions.*;

@QuarkusTest
public class StoreEventObserverTest {

  @Inject
  StoreEventObserver storeEventObserver;

  @Inject StoreOutboxRepository outboxRepository;

  @InjectMock
  LegacyStoreManagerGateway legacyGateway;

  @BeforeEach
  @Transactional
  public void setup() {
    outboxRepository.deleteAll();
    Store.deleteAll();
    reset(legacyGateway);
  }

  @Test
  public void testStoreCreatedOutboxEntryCallsLegacyGateway() {
    String id = createOutboxEntry(StoreEventType.CREATED);
    storeEventObserver.onOutboxQueued(new StoreOutboxQueuedEvent(id));
    verify(legacyGateway, times(1)).createStoreOnLegacySystem(any(Store.class));
    assertNotNull(findEntry(id).processedAt);
  }

  @Test
  public void testStoreUpdatedOutboxEntryCallsLegacyGateway() {
    String id = createOutboxEntry(StoreEventType.UPDATED);
    storeEventObserver.onOutboxQueued(new StoreOutboxQueuedEvent(id));
    verify(legacyGateway, times(1)).updateStoreOnLegacySystem(any(Store.class));
  }

  @Test
  public void testFailedDeliveryRemainsPendingForRetry() {
    doThrow(new IllegalStateException("legacy offline"))
        .when(legacyGateway)
        .createStoreOnLegacySystem(any(Store.class));

    String id = createOutboxEntry(StoreEventType.CREATED);
    storeEventObserver.onOutboxQueued(new StoreOutboxQueuedEvent(id));

    StoreOutboxEntry failed = findEntry(id);
    assertNull(failed.processedAt);
    assertEquals(1, failed.attempts);
    assertTrue(failed.lastError.contains("legacy offline"));
  }

  @Transactional(TxType.REQUIRES_NEW)
  String createOutboxEntry(StoreEventType type) {
    StoreOutboxEntry entry = new StoreOutboxEntry();
    entry.id = UUID.randomUUID().toString();
    entry.storeId = 42L;
    entry.eventType = type.name();
    entry.storeName = "Test Store";
    entry.quantityProductsInStock = 100;
    entry.createdAt = LocalDateTime.now();
    entry.nextAttemptAt = entry.createdAt;
    outboxRepository.persist(entry);
    return entry.id;
  }

  @Transactional(TxType.REQUIRES_NEW)
  StoreOutboxEntry findEntry(String id) {
    return outboxRepository.findById(id);
  }
}
