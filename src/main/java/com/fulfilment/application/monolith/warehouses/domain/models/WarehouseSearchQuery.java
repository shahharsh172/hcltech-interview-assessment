package com.fulfilment.application.monolith.warehouses.domain.models;

/**
 * Normalized and validated search criteria for active warehouses.
 *
 * All filters are optional; a null filter means "do not restrict on this field". Filters
 * are combined with AND logic.
 */
public record WarehouseSearchQuery(
    String location,
    Integer minCapacity,
    Integer maxCapacity,
    SortField sortBy,
    SortDirection sortOrder,
    int page,
    int pageSize) {

  public enum SortField {
    CREATED_AT("createdAt"),
    CAPACITY("capacity");

    private final String value;

    SortField(String value) {
      this.value = value;
    }

    public String value() {
      return value;
    }

    public static SortField fromValue(String value) {
      for (SortField field : values()) {
        if (field.value.equalsIgnoreCase(value)) {
          return field;
        }
      }
      throw new IllegalArgumentException(
          "Invalid sortBy '" + value + "', expected one of: createdAt, capacity");
    }
  }

  public enum SortDirection {
    ASC,
    DESC;

    public static SortDirection fromValue(String value) {
      for (SortDirection direction : values()) {
        if (direction.name().equalsIgnoreCase(value)) {
          return direction;
        }
      }
      throw new IllegalArgumentException(
          "Invalid sortOrder '" + value + "', expected one of: asc, desc");
    }
  }
}
