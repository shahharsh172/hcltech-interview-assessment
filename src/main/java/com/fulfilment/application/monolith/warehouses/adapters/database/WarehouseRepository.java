package com.fulfilment.application.monolith.warehouses.adapters.database;

import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import com.fulfilment.application.monolith.warehouses.domain.models.WarehousePage;
import com.fulfilment.application.monolith.warehouses.domain.models.WarehouseSearchQuery;
import com.fulfilment.application.monolith.warehouses.domain.ports.WarehouseStore;
import io.quarkus.hibernate.orm.panache.PanacheRepository;
import io.quarkus.panache.common.Page;
import io.quarkus.panache.common.Parameters;
import io.quarkus.panache.common.Sort;
import jakarta.enterprise.context.ApplicationScoped;
import java.util.ArrayList;
import java.util.List;

@ApplicationScoped
public class WarehouseRepository implements WarehouseStore, PanacheRepository<DbWarehouse> {

  @Override
  public List<Warehouse> getAll() {
    return this.listAll().stream().map(DbWarehouse::toWarehouse).toList();
  }

  @Override
  public void create(Warehouse warehouse) {
    DbWarehouse dbWarehouse = new DbWarehouse();
    dbWarehouse.businessUnitCode = warehouse.businessUnitCode;
    dbWarehouse.location = warehouse.location;
    dbWarehouse.capacity = warehouse.capacity;
    dbWarehouse.stock = warehouse.stock;
    dbWarehouse.createdAt = warehouse.createdAt;
    dbWarehouse.archivedAt = warehouse.archivedAt;
    
    this.persist(dbWarehouse);
  }

  @Override
  public void update(Warehouse warehouse) {
    DbWarehouse dbWarehouse = find("businessUnitCode", warehouse.businessUnitCode).firstResult();
    if (dbWarehouse == null) {
      throw new IllegalArgumentException(
          "Warehouse with business unit code '" + warehouse.businessUnitCode + "' does not exist");
    }

    dbWarehouse.location = warehouse.location;
    dbWarehouse.capacity = warehouse.capacity;
    dbWarehouse.stock = warehouse.stock;
    dbWarehouse.archivedAt = warehouse.archivedAt;

    // Flush inside the caller's transaction so the @Version check is enforced here
    // and concurrent modifications surface as an OptimisticLockException.
    getEntityManager().flush();
  }

  @Override
  public void remove(Warehouse warehouse) {
    // TODO Auto-generated method stub
    throw new UnsupportedOperationException("Unimplemented method 'remove'");
  }

  @Override
  public Warehouse findByBusinessUnitCode(String buCode) {
    DbWarehouse dbWarehouse = find("businessUnitCode", buCode).firstResult();
    return dbWarehouse != null ? dbWarehouse.toWarehouse() : null;
  }

  @Override
  public WarehousePage search(WarehouseSearchQuery query) {
    // Archived warehouses are never returned by search.
    List<String> conditions = new ArrayList<>();
    conditions.add("archivedAt is null");
    Parameters parameters = new Parameters();

    if (query.location() != null) {
      conditions.add("location = :location");
      parameters.and("location", query.location());
    }
    if (query.minCapacity() != null) {
      conditions.add("capacity >= :minCapacity");
      parameters.and("minCapacity", query.minCapacity());
    }
    if (query.maxCapacity() != null) {
      conditions.add("capacity <= :maxCapacity");
      parameters.and("maxCapacity", query.maxCapacity());
    }

    String hql = String.join(" and ", conditions);
    Sort sort =
        query.sortOrder() == WarehouseSearchQuery.SortDirection.DESC
            ? Sort.descending(query.sortBy().value())
            : Sort.ascending(query.sortBy().value());

    var panacheQuery = find(hql, sort, parameters);
    long totalItems = panacheQuery.count();
    List<Warehouse> items =
        panacheQuery.page(Page.of(query.page(), query.pageSize())).list().stream()
            .map(DbWarehouse::toWarehouse)
            .toList();

    return WarehousePage.of(items, query.page(), query.pageSize(), totalItems);
  }
}
