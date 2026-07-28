package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.models.Location;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.ports.CreateWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.LocationResolver;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.transaction.Transactional;

@ApplicationScoped
public class CreateWarehouseUseCase implements CreateWarehouseOperation {

  private final WarehouseStore warehouseStore;
  private final LocationResolver locationResolver;

  public CreateWarehouseUseCase(WarehouseStore warehouseStore, LocationResolver locationResolver) {
    this.warehouseStore = warehouseStore;
    this.locationResolver = locationResolver;
  }

  @Override
  @Transactional
  public void create(Warehouse warehouse) {
    // Validation 1: Business unit code must be unique
    Warehouse existing = warehouseStore.findByBusinessUnitCode(warehouse.businessUnitCode);
    if (existing != null) {
      throw new IllegalArgumentException(
          "Warehouse with business unit code '" + warehouse.businessUnitCode + "' already exists");
    }

    // Validation 2: Location must be valid (must exist)
    Location location = locationResolver.resolveByIdentifier(warehouse.location);
    if (location == null) {
      throw new IllegalArgumentException(
          "Location '" + warehouse.location + "' is not valid");
    }

    // Validation 3: Capacity validation
    // - Capacity cannot exceed location's max capacity
    if (warehouse.capacity > location.maxCapacity()) {
      throw new IllegalArgumentException(
          "Warehouse capacity (" + warehouse.capacity + 
          ") exceeds location max capacity (" + location.maxCapacity() + ")");
    }

    // - Stock cannot exceed capacity
    if (warehouse.stock > warehouse.capacity) {
      throw new IllegalArgumentException(
          "Warehouse stock (" + warehouse.stock + 
          ") exceeds warehouse capacity (" + warehouse.capacity + ")");
    }

    // Lock a durable row for this location before checking aggregate allocation. This makes the
    // check-and-create sequence safe across threads and application instances.
    var usage = warehouseStore.getActiveUsageForUpdate(warehouse.location, null);
    if (usage.activeWarehouseCount() >= location.maxNumberOfWarehouses()) {
      throw new IllegalArgumentException(
          "Location '" + warehouse.location + "' already has its maximum of "
              + location.maxNumberOfWarehouses() + " active warehouses");
    }

    long projectedCapacity = usage.totalCapacity() + warehouse.capacity;
    if (projectedCapacity > location.maxCapacity()) {
      throw new IllegalArgumentException(
          "Total warehouse capacity (" + projectedCapacity + ") exceeds location max capacity ("
              + location.maxCapacity() + ")");
    }

    // Set creation timestamp
    warehouse.createdAt = java.time.LocalDateTime.now();

    // All validations passed, create the warehouse
    warehouseStore.create(warehouse);
  }
}
