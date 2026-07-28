package com.fulfilment.application.monolith.warehouses.domain.models;

import java.util.List;

/** A single page of warehouse search results together with its pagination metadata. */
public record WarehousePage(
    List<Warehouse> items, int page, int pageSize, long totalItems, int totalPages) {

  public static WarehousePage of(List<Warehouse> items, int page, int pageSize, long totalItems) {
    int totalPages = pageSize > 0 ? (int) Math.ceil((double) totalItems / pageSize) : 0;
    return new WarehousePage(items, page, pageSize, totalItems, totalPages);
  }
}
