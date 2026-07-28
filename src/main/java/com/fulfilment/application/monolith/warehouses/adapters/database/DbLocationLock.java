package com.fulfilment.application.monolith.warehouses.adapters.database;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * One durable row per location used to serialize allocation checks across application instances.
 */
@Entity
@Table(name = "warehouse_location_lock")
public class DbLocationLock {

  @Id public String location;

  public DbLocationLock() {}

  public DbLocationLock(String location) {
    this.location = location;
  }
}