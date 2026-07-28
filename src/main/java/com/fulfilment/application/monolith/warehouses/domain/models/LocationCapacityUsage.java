package com.fulfilment.application.monolith.warehouses.domain.models;

/** Active warehouse allocation currently consumed at a location. */
public record LocationCapacityUsage(long activeWarehouseCount, long totalCapacity) {}