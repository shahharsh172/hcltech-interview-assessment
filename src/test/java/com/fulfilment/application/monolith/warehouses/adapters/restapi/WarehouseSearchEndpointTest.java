package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;

import com.fulfilment.application.monolith.warehouses.adapters.database.WarehouseRepository;
import com.fulfilment.application.monolith.warehouses.domain.models.Warehouse;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integration tests for GET /warehouse/search.
 *
 * Exercises the endpoint over HTTP against a real persistence layer, covering filtering,
 * AND combination, exclusion of archived warehouses, sorting, pagination and validation.
 */
@QuarkusTest
public class WarehouseSearchEndpointTest {

  private static final String PATH = "/warehouse/search";

  @Inject WarehouseRepository warehouseRepository;

  @Inject EntityManager em;

  @BeforeEach
  @Transactional
  public void setup() {
    em.createQuery("DELETE FROM DbWarehouse").executeUpdate();

    create("SRCH.001", "AMSTERDAM-001", 100, 10, LocalDateTime.of(2024, 1, 1, 0, 0), null);
    create("SRCH.002", "AMSTERDAM-001", 50, 5, LocalDateTime.of(2023, 1, 1, 0, 0), null);
    create("SRCH.003", "ZWOLLE-001", 40, 20, LocalDateTime.of(2022, 1, 1, 0, 0), null);
    create("SRCH.004", "TILBURG-001", 30, 27, LocalDateTime.of(2021, 1, 1, 0, 0), null);
    // Archived warehouse: must never appear in search results.
    create(
        "SRCH.005",
        "AMSTERDAM-001",
        75,
        1,
        LocalDateTime.of(2020, 1, 1, 0, 0),
        LocalDateTime.of(2025, 1, 1, 0, 0));
  }

  @Transactional
  void create(
      String code,
      String location,
      int capacity,
      int stock,
      LocalDateTime createdAt,
      LocalDateTime archivedAt) {
    Warehouse warehouse = new Warehouse();
    warehouse.businessUnitCode = code;
    warehouse.location = location;
    warehouse.capacity = capacity;
    warehouse.stock = stock;
    warehouse.createdAt = createdAt;
    warehouse.archivedAt = archivedAt;
    warehouseRepository.create(warehouse);
  }

  @Test
  public void testSearchWithoutFiltersReturnsOnlyActiveWarehouses() {
    given()
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(4))
        .body("totalPages", equalTo(1))
        .body("page", equalTo(0))
        .body("pageSize", equalTo(10))
        .body("items", hasSize(4))
        .body(not(containsString("SRCH.005")));
  }

  @Test
  public void testFilterByLocation() {
    given()
        .queryParam("location", "AMSTERDAM-001")
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(2))
        .body("items.businessUnitCode", contains("SRCH.002", "SRCH.001"));
  }

  @Test
  public void testFiltersAreCombinedWithAndLogic() {
    given()
        .queryParam("location", "AMSTERDAM-001")
        .queryParam("minCapacity", 60)
        .queryParam("maxCapacity", 120)
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(1))
        .body("items.businessUnitCode", contains("SRCH.001"));
  }

  @Test
  public void testCapacityRangeIsInclusive() {
    given()
        .queryParam("minCapacity", 40)
        .queryParam("maxCapacity", 50)
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(2))
        .body("items.capacity", contains(40, 50));
  }

  @Test
  public void testNoMatchesReturnsEmptyPage() {
    given()
        .queryParam("location", "VETSBY-001")
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(0))
        .body("totalPages", equalTo(0))
        .body("items", empty());
  }

  @Test
  public void testSortByCapacityDescending() {
    given()
        .queryParam("sortBy", "capacity")
        .queryParam("sortOrder", "desc")
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("items.capacity", contains(100, 50, 40, 30));
  }

  @Test
  public void testDefaultSortIsCreatedAtAscending() {
    given()
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("items.businessUnitCode", contains("SRCH.004", "SRCH.003", "SRCH.002", "SRCH.001"));
  }

  @Test
  public void testPaginationReturnsRequestedSlice() {
    given()
        .queryParam("sortBy", "capacity")
        .queryParam("pageSize", 2)
        .queryParam("page", 0)
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(4))
        .body("totalPages", equalTo(2))
        .body("items.capacity", contains(30, 40));

    given()
        .queryParam("sortBy", "capacity")
        .queryParam("pageSize", 2)
        .queryParam("page", 1)
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("page", equalTo(1))
        .body("items.capacity", contains(50, 100));
  }

  @Test
  public void testPageBeyondLastPageReturnsEmptyItems() {
    given()
        .queryParam("page", 5)
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(4))
        .body("items", empty());
  }

  @Test
  public void testPageSizeIsCappedAtHundred() {
    given()
        .queryParam("pageSize", 500)
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("pageSize", equalTo(100));
  }

  @Test
  public void testBlankLocationIsTreatedAsNoFilter() {
    given()
        .queryParam("location", "   ")
        .when()
        .get(PATH)
        .then()
        .statusCode(200)
        .body("totalItems", equalTo(4));
  }

  @Test
  public void testInvalidSortByReturnsBadRequest() {
    given().queryParam("sortBy", "stock").when().get(PATH).then().statusCode(400);
  }

  @Test
  public void testInvalidSortOrderReturnsBadRequest() {
    given().queryParam("sortOrder", "sideways").when().get(PATH).then().statusCode(400);
  }

  @Test
  public void testMinCapacityGreaterThanMaxCapacityReturnsBadRequest() {
    given()
        .queryParam("minCapacity", 90)
        .queryParam("maxCapacity", 10)
        .when()
        .get(PATH)
        .then()
        .statusCode(400);
  }

  @Test
  public void testNegativePageReturnsBadRequest() {
    given().queryParam("page", -1).when().get(PATH).then().statusCode(400);
  }

  @Test
  public void testZeroPageSizeReturnsBadRequest() {
    given().queryParam("pageSize", 0).when().get(PATH).then().statusCode(400);
  }
}
