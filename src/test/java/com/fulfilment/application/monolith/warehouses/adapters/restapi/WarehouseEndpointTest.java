package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;

import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import jakarta.persistence.EntityManager;
import jakarta.transaction.Transactional;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Integration tests for the warehouse REST adapter: listing, creation, retrieval, archiving and
 * replacement, including the validation errors surfaced by the domain use cases.
 *
 * Every test provisions its own business unit code so the class is independent of the seed data
 * and of the other test classes.
 */
@QuarkusTest
public class WarehouseEndpointTest {

  private static final String PATH = "/warehouse";
  private static final AtomicInteger SEQUENCE = new AtomicInteger();

  @Inject EntityManager entityManager;

  @BeforeEach
  @Transactional
  void cleanWarehouses() {
    entityManager.createQuery("DELETE FROM DbWarehouse").executeUpdate();
  }

  private String nextCode() {
    return "EP." + System.nanoTime() + "." + SEQUENCE.incrementAndGet();
  }

  private String body(String code, String location, int capacity, int stock) {
    return "{\"businessUnitCode\":\"" + code + "\",\"location\":\"" + location
        + "\",\"capacity\":" + capacity + ",\"stock\":" + stock + "}";
  }

  private String create(String location, int capacity, int stock) {
    String code = nextCode();
    given()
        .contentType("application/json")
        .body(body(code, location, capacity, stock))
        .when()
        .post(PATH)
        .then()
        .statusCode(201)
        .body("businessUnitCode", equalTo(code))
        .body("location", equalTo(location))
        .body("capacity", equalTo(capacity))
        .body("stock", equalTo(stock));
    return code;
  }

  @Test
  public void testCreateAndListWarehouse() {
    String code = create("AMSTERDAM-001", 60, 20);

    given().when().get(PATH).then().statusCode(200).body(containsString(code));
  }

  @Test
  public void testCreateWithoutStockDefaultsToZero() {
    String code = nextCode();
    given()
        .contentType("application/json")
        .body("{\"businessUnitCode\":\"" + code + "\",\"location\":\"ZWOLLE-002\",\"capacity\":30}")
        .when()
        .post(PATH)
        .then()
        .statusCode(201)
        .body("stock", equalTo(0));
  }

  @Test
  public void testCreateWithDuplicateCodeIsRejected() {
    String code = create("AMSTERDAM-001", 40, 10);

    given()
        .contentType("application/json")
        .body(body(code, "AMSTERDAM-001", 40, 10))
        .when()
        .post(PATH)
        .then()
        .statusCode(400)
        .body(containsString("already exists"));
  }

  @Test
  public void testCreateWithUnknownLocationIsRejected() {
    given()
        .contentType("application/json")
        .body(body(nextCode(), "MARS-001", 10, 1))
        .when()
        .post(PATH)
        .then()
        .statusCode(400)
        .body(containsString("is not valid"));
  }

  @Test
  public void testCreateExceedingLocationCapacityIsRejected() {
    given()
        .contentType("application/json")
        .body(body(nextCode(), "TILBURG-001", 41, 1))
        .when()
        .post(PATH)
        .then()
        .statusCode(400)
        .body(containsString("exceeds location max capacity"));
  }

  @Test
  public void testCreateWithStockAboveCapacityIsRejected() {
    given()
        .contentType("application/json")
        .body(body(nextCode(), "TILBURG-001", 20, 21))
        .when()
        .post(PATH)
        .then()
        .statusCode(400)
        .body(containsString("exceeds warehouse capacity"));
  }

  @Test
  public void testGetWarehouseByBusinessUnitCode() {
    String code = create("EINDHOVEN-001", 55, 5);

    given()
        .when()
        .get(PATH + "/" + code)
        .then()
        .statusCode(200)
        .body("businessUnitCode", equalTo(code))
        .body("location", equalTo("EINDHOVEN-001"));
  }

  @Test
  public void testGetUnknownWarehouseReturnsNotFound() {
    given().when().get(PATH + "/DOES-NOT-EXIST").then().statusCode(404);
  }

  @Test
  public void testArchiveWarehouseRemovesItFromSearch() {
    String code = create("HELMOND-001", 45, 5);

    given().when().delete(PATH + "/" + code).then().statusCode(204);

    given()
        .queryParam("location", "HELMOND-001")
        .when()
        .get(PATH + "/search")
        .then()
        .statusCode(200)
        .body(not(containsString(code)));
  }

  @Test
  public void testArchiveUnknownWarehouseReturnsNotFound() {
    given().when().delete(PATH + "/DOES-NOT-EXIST").then().statusCode(404);
  }

  @Test
  public void testReplaceWarehouseUpdatesLocationAndCapacity() {
    String code = create("ZWOLLE-001", 40, 10);

    given()
        .contentType("application/json")
        .body(body(code, "AMSTERDAM-002", 70, 30))
        .when()
        .post(PATH + "/" + code + "/replacement")
        .then()
        .statusCode(200)
        .body("businessUnitCode", equalTo(code))
        .body("location", equalTo("AMSTERDAM-002"))
        .body("capacity", equalTo(70))
        .body("stock", equalTo(30));

    given()
        .when()
        .get(PATH + "/" + code)
        .then()
        .statusCode(200)
        .body("location", equalTo("AMSTERDAM-002"));
  }

  @Test
  public void testReplaceUnknownWarehouseIsRejected() {
    given()
        .contentType("application/json")
        .body(body("DOES-NOT-EXIST", "ZWOLLE-001", 20, 5))
        .when()
        .post(PATH + "/DOES-NOT-EXIST/replacement")
        .then()
        .statusCode(400)
        .body(containsString("does not exist"));
  }

  @Test
  public void testReplaceArchivedWarehouseIsRejected() {
    String code = create("VETSBY-001", 80, 10);
    given().when().delete(PATH + "/" + code).then().statusCode(204);

    given()
        .contentType("application/json")
        .body(body(code, "VETSBY-001", 90, 10))
        .when()
        .post(PATH + "/" + code + "/replacement")
        .then()
        .statusCode(400)
        .body(containsString("archived"));
  }

  @Test
  public void testReplaceExceedingLocationCapacityIsRejected() {
    String code = create("ZWOLLE-001", 40, 10);

    given()
        .contentType("application/json")
        .body(body(code, "ZWOLLE-001", 41, 10))
        .when()
        .post(PATH + "/" + code + "/replacement")
        .then()
        .statusCode(400)
        .body(containsString("exceeds location max capacity"));
  }
}
