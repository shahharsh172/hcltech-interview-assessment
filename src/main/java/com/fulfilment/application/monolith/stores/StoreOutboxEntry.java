package com.fulfilment.application.monolith.stores;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.LocalDateTime;

@Entity
@Table(
    name = "store_outbox",
    indexes = @Index(name = "idx_store_outbox_due", columnList = "processedAt,nextAttemptAt"))
public class StoreOutboxEntry {

  @Id public String id;
  @Version public Long version;
  public Long storeId;
  @Column(nullable = false) public String eventType;
  public String storeName;
  public int quantityProductsInStock;
  @Column(nullable = false) public LocalDateTime createdAt;
  @Column(nullable = false) public LocalDateTime nextAttemptAt;
  public LocalDateTime processedAt;
  public int attempts;
  @Column(length = 1000) public String lastError;
}