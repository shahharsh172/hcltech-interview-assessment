package com.fulfilment.application.monolith.stores;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.notNullValue;

import io.quarkus.test.junit.QuarkusTest;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

/**
 * Integration tests for the store REST resource, covering the happy paths as well as the
 * validation and not-found responses produced by the resource and its exception mapper.
 */
@QuarkusTest
public class StoreEndpointTest {

  private static final String PATH = "/store";
  private static final AtomicInteger SEQUENCE = new AtomicInteger();

  private String nextName() {
    return "STORE_" + System.nanoTime() + "_" + SEQUENCE.incrementAndGet();
  }

  private int create(String name, int quantity) {
    return given()
        .contentType("application/json")
        .body("{\"name\":\"" + name + "\",\"quantityProductsInStock\":" + quantity + "}")
        .when()
        .post(PATH)
        .then()
        .statusCode(201)
        .body("id", notNullValue())
        .body("name", equalTo(name))
        .extract()
        .path("id");
  }

  @Test
  public void testCreateAndListStores() {
    String name = nextName();
    create(name, 7);

    given().when().get(PATH).then().statusCode(200).body(containsString(name));
  }

  @Test
  public void testGetSingleStore() {
    String name = nextName();
    int id = create(name, 3);

    given()
        .when()
        .get(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(name))
        .body("quantityProductsInStock", equalTo(3));
  }

  @Test
  public void testGetUnknownStoreReturnsNotFound() {
    given()
        .when()
        .get(PATH + "/999999")
        .then()
        .statusCode(404)
        .body("error", containsString("does not exist"));
  }

  @Test
  public void testCreateWithIdSetIsRejected() {
    given()
        .contentType("application/json")
        .body("{\"id\":123,\"name\":\"" + nextName() + "\",\"quantityProductsInStock\":1}")
        .when()
        .post(PATH)
        .then()
        .statusCode(422)
        .body("error", containsString("Id was invalidly set"));
  }

  @Test
  public void testUpdateStore() {
    int id = create(nextName(), 1);
    String updatedName = nextName();

    given()
        .contentType("application/json")
        .body("{\"name\":\"" + updatedName + "\",\"quantityProductsInStock\":42}")
        .when()
        .put(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(updatedName))
        .body("quantityProductsInStock", equalTo(42));
  }

  @Test
  public void testUpdateWithoutNameIsRejected() {
    int id = create(nextName(), 1);

    given()
        .contentType("application/json")
        .body("{\"quantityProductsInStock\":5}")
        .when()
        .put(PATH + "/" + id)
        .then()
        .statusCode(422)
        .body("error", containsString("Store Name was not set"));
  }

  @Test
  public void testUpdateUnknownStoreReturnsNotFound() {
    given()
        .contentType("application/json")
        .body("{\"name\":\"" + nextName() + "\",\"quantityProductsInStock\":1}")
        .when()
        .put(PATH + "/999999")
        .then()
        .statusCode(404);
  }

  @Test
  public void testPatchStore() {
    int id = create(nextName(), 4);
    String patchedName = nextName();

    given()
        .contentType("application/json")
        .body("{\"name\":\"" + patchedName + "\",\"quantityProductsInStock\":9}")
        .when()
        .patch(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(patchedName))
        .body("quantityProductsInStock", equalTo(9));
  }

  @Test
  public void testPatchQuantityOnlyAcceptsZero() {
    int id = create(nextName(), 4);

    given()
        .contentType("application/json")
        .body("{\"quantityProductsInStock\":0}")
        .when()
        .patch(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("quantityProductsInStock", equalTo(0));
  }

  @Test
  public void testPatchNameOnlyPreservesQuantity() {
    int id = create(nextName(), 4);
    String patchedName = nextName();

    given()
        .contentType("application/json")
        .body("{\"name\":\"" + patchedName + "\"}")
        .when()
        .patch(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(patchedName))
        .body("quantityProductsInStock", equalTo(4));
  }

  @Test
  public void testPatchNullQuantityIsRejected() {
    int id = create(nextName(), 4);
    given()
        .contentType("application/json")
        .body("{\"quantityProductsInStock\":null}")
        .when()
        .patch(PATH + "/" + id)
        .then()
        .statusCode(422);
  }

  @Test
  public void testPatchFractionalQuantityIsRejected() {
    int id = create(nextName(), 4);
    given()
        .contentType("application/json")
        .body("{\"quantityProductsInStock\":1.5}")
        .when()
        .patch(PATH + "/" + id)
        .then()
        .statusCode(422);
  }

  @Test
  public void testPatchUnknownStoreReturnsNotFound() {
    given()
        .contentType("application/json")
        .body("{\"name\":\"" + nextName() + "\",\"quantityProductsInStock\":1}")
        .when()
        .patch(PATH + "/999999")
        .then()
        .statusCode(404);
  }

  @Test
  public void testDeleteStore() {
    int id = create(nextName(), 2);

    given().when().delete(PATH + "/" + id).then().statusCode(204);
    given().when().get(PATH + "/" + id).then().statusCode(404);
  }

  @Test
  public void testDeleteUnknownStoreReturnsNotFound() {
    given().when().delete(PATH + "/999999").then().statusCode(404);
  }
}
