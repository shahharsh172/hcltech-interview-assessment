package com.fulfilment.application.monolith.warehouses.domain.usecases;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.fulfilment.application.monolith.warehouses.adapters.database.WarehouseRepository;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.ArchiveWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.CreateWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.ReplaceWarehouseOperation;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

@QuarkusTest
class WarehouseLocationInvariantTest {

  @Inject CreateWarehouseOperation createOperation;
  @Inject ReplaceWarehouseOperation replaceOperation;
  @Inject ArchiveWarehouseOperation archiveOperation;
  @Inject WarehouseRepository repository;
  @Inject EntityManager entityManager;

  @BeforeEach
  @Transactional
  void cleanWarehouses() {
    entityManager.createQuery("DELETE FROM DbWarehouse").executeUpdate();
  }

  @Test
  void createRejectsMoreThanLocationWarehouseLimit() {
    create("COUNT-1", "ZWOLLE-002", 20);
    create("COUNT-2", "ZWOLLE-002", 20);

    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> create("COUNT-3", "ZWOLLE-002", 5));
    assertTrue(error.getMessage().contains("maximum of 2 active warehouses"));
  }

  @Test
  void createRejectsAggregateCapacityAboveLocationLimit() {
    create("CAPACITY-1", "AMSTERDAM-001", 60);

    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> create("CAPACITY-2", "AMSTERDAM-001", 50));
    assertTrue(error.getMessage().contains("Total warehouse capacity (110)"));
  }

  @Test
  void archivedWarehouseReleasesLocationAllocation() {
    create("ARCHIVED-ALLOCATION", "ZWOLLE-001", 40);
    archiveOperation.archive(repository.findByBusinessUnitCode("ARCHIVED-ALLOCATION"));

    create("NEW-ALLOCATION", "ZWOLLE-001", 40);
    assertEquals("ZWOLLE-001", repository.findByBusinessUnitCode("NEW-ALLOCATION").location);
  }

  @Test
  void sameLocationReplacementExcludesArchivedPredecessorFromCapacity() {
    create("SAME-LOCATION", "AMSTERDAM-001", 60);

    replace("SAME-LOCATION", "AMSTERDAM-001", 100);

    assertEquals(100, repository.findByBusinessUnitCode("SAME-LOCATION").capacity);
    assertEquals(2, repository.count("businessUnitCode", "SAME-LOCATION"));
  }

  @Test
  void replacementRejectsFullTargetLocation() {
    create("TARGET-FULL", "ZWOLLE-001", 20);
    create("MOVING", "AMSTERDAM-001", 20);

    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> replace("MOVING", "ZWOLLE-001", 20));
    assertTrue(error.getMessage().contains("maximum of 1 active warehouses"));
  }

  @Test
  void replacementRejectsAggregateTargetCapacity() {
    create("TARGET-CAPACITY", "AMSTERDAM-001", 60);
    create("MOVING-CAPACITY", "ZWOLLE-002", 20);

    IllegalArgumentException error =
        assertThrows(
            IllegalArgumentException.class,
            () -> replace("MOVING-CAPACITY", "AMSTERDAM-001", 50));
    assertTrue(error.getMessage().contains("Total warehouse capacity (110)"));
  }

  private void create(String code, String location, int capacity) {
    Warehouse warehouse = new Warehouse();
    warehouse.businessUnitCode = code;
    warehouse.location = location;
    warehouse.capacity = capacity;
    warehouse.stock = 0;
    createOperation.create(warehouse);
  }

  private void replace(String code, String location, int capacity) {
    Warehouse replacement = new Warehouse();
    replacement.businessUnitCode = code;
    replacement.location = location;
    replacement.capacity = capacity;
    replacement.stock = 0;
    replaceOperation.replace(replacement);
  }
}