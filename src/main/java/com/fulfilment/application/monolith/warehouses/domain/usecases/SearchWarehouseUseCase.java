package com.fulfilment.application.monolith.warehouses.domain.usecases;

import com.fulfilment.application.monolith.warehouses.domain.models.WarehousePage;
import com.fulfilment.application.monolith.warehouses.domain.models.WarehouseSearchQuery;
import com.fulfilment.application.monolith.warehouses.domain.models.WarehouseSearchQuery.SortDirection;
import com.fulfilment.application.monolith.warehouses.domain.models.WarehouseSearchQuery.SortField;
import com.fulfilment.application.monolith.warehouses.domain.ports.SearchWarehouseOperation;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import jakarta.enterprise.context.ApplicationScoped;

@ApplicationScoped
public class SearchWarehouseUseCase implements SearchWarehouseOperation {

  static final int DEFAULT_PAGE_SIZE = 10;
  static final int MAX_PAGE_SIZE = 100;

  private final WarehouseStore warehouseStore;

  public SearchWarehouseUseCase(WarehouseStore warehouseStore) {
    this.warehouseStore = warehouseStore;
  }

  @Override
  public WarehousePage search(
      String location,
      Integer minCapacity,
      Integer maxCapacity,
      String sortBy,
      String sortOrder,
      Integer page,
      Integer pageSize) {

    String normalizedLocation = normalize(location);

    if (minCapacity != null && minCapacity < 0) {
      throw new IllegalArgumentException("minCapacity cannot be negative");
    }
    if (maxCapacity != null && maxCapacity < 0) {
      throw new IllegalArgumentException("maxCapacity cannot be negative");
    }
    if (minCapacity != null && maxCapacity != null && minCapacity > maxCapacity) {
      throw new IllegalArgumentException(
          "minCapacity (" + minCapacity + ") cannot be greater than maxCapacity (" + maxCapacity + ")");
    }

    SortField sortField =
        normalize(sortBy) == null ? SortField.CREATED_AT : SortField.fromValue(sortBy.trim());
    SortDirection sortDirection =
        normalize(sortOrder) == null ? SortDirection.ASC : SortDirection.fromValue(sortOrder.trim());

    int resolvedPage = page == null ? 0 : page;
    if (resolvedPage < 0) {
      throw new IllegalArgumentException("page cannot be negative");
    }

    int resolvedPageSize = pageSize == null ? DEFAULT_PAGE_SIZE : pageSize;
    if (resolvedPageSize < 1) {
      throw new IllegalArgumentException("pageSize must be at least 1");
    }
    // Cap rather than reject, so a client asking for more than we allow still gets a
    // usable response instead of an error.
    resolvedPageSize = Math.min(resolvedPageSize, MAX_PAGE_SIZE);

    var query =
        new WarehouseSearchQuery(
            normalizedLocation,
            minCapacity,
            maxCapacity,
            sortField,
            sortDirection,
            resolvedPage,
            resolvedPageSize);

    return warehouseStore.search(query);
  }

  private static String normalize(String value) {
    if (value == null) {
      return null;
    }
    String trimmed = value.trim();
    return trimmed.isEmpty() ? null : trimmed;
  }
}
