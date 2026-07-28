package com.fulfilment.application.monolith.warehouses.domain.ports;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.models.WarehousePage;
import com.fulfilment.application.monolith.warehouses.domain.models.WarehouseSearchQuery;
import com.fulfilment.application.monolith.warehouses.domain.models.LocationCapacityUsage;
import java.util.List;

public interface WarehouseStore {

  List<Warehouse> getAll();

  void create(Warehouse warehouse);

  void update(Warehouse warehouse);

  void remove(Warehouse warehouse);

  Warehouse findByBusinessUnitCode(String buCode);

  /**
   * Locks the location allocation and returns active usage, optionally excluding one warehouse.
   * The caller must hold a transaction until its create/replace operation completes.
   */
  LocationCapacityUsage getActiveUsageForUpdate(
      String location, String excludedBusinessUnitCode);

  /** Returns a page of non-archived warehouses matching all criteria of the given query. */
  WarehousePage search(WarehouseSearchQuery query);
}
