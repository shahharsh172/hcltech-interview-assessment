package com.fulfilment.application.monolith.warehouses.domain.ports;

import com.fulfilment.application.monolith.warehouses.domain.models.WarehousePage;

public interface SearchWarehouseOperation {

  /**
   * Searches active warehouses.
   *
   * @param location optional location identifier filter
   * @param minCapacity optional inclusive lower bound on capacity
   * @param maxCapacity optional inclusive upper bound on capacity
   * @param sortBy sort field, {@code createdAt} when null
   * @param sortOrder sort direction, {@code asc} when null
   * @param page zero-indexed page number, {@code 0} when null
   * @param pageSize page size, {@code 10} when null
   */
  WarehousePage search(
      String location,
      Integer minCapacity,
      Integer maxCapacity,
      String sortBy,
      String sortOrder,
      Integer page,
      Integer pageSize);
}
