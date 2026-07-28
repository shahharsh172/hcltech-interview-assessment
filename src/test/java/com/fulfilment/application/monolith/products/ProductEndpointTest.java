package com.fulfilment.application.monolith.products;

import static io.restassured.RestAssured.given;
import static org.hamcrest.CoreMatchers.containsString;
import static org.hamcrest.CoreMatchers.equalTo;
import static org.hamcrest.CoreMatchers.notNullValue;
import static org.hamcrest.core.IsNot.not;

import io.quarkus.test.junit.QuarkusTest;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;

@QuarkusTest
public class ProductEndpointTest {

  private static final String PATH = "product";
  private static final AtomicInteger SEQUENCE = new AtomicInteger();

  private String nextName() {
    return "PROD_" + System.nanoTime() + "_" + SEQUENCE.incrementAndGet();
  }

  private int create(String name, int stock) {
    return given()
        .contentType("application/json")
        .body("{\"name\":\"" + name + "\",\"stock\":" + stock + "}")
        .when()
        .post(PATH)
        .then()
        .statusCode(201)
        .body("id", notNullValue())
        .extract()
        .path("id");
  }

  @Test
  public void testCrudProduct() {
    final String path = "product";

    // List all, should have all 3 products the database has initially:
    given()
        .when()
        .get(path)
        .then()
        .statusCode(200)
        .body(containsString("TONSTAD"), containsString("KALLAX"), containsString("BESTÅ"));

    // Delete the TONSTAD:
    given().when().delete(path + "/1").then().statusCode(204);

    // List all, TONSTAD should be missing now:
    given()
        .when()
        .get(path)
        .then()
        .statusCode(200)
        .body(not(containsString("TONSTAD")), containsString("KALLAX"), containsString("BESTÅ"));
  }

  @Test
  public void testGetSingleProduct() {
    String name = nextName();
    int id = create(name, 12);

    given()
        .when()
        .get(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(name))
        .body("stock", equalTo(12));
  }

  @Test
  public void testGetUnknownProductReturnsNotFound() {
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
        .body("{\"id\":123,\"name\":\"" + nextName() + "\",\"stock\":1}")
        .when()
        .post(PATH)
        .then()
        .statusCode(422)
        .body("error", containsString("Id was invalidly set"));
  }

  @Test
  public void testUpdateProduct() {
    int id = create(nextName(), 1);
    String updatedName = nextName();

    given()
        .contentType("application/json")
        .body("{\"name\":\"" + updatedName + "\",\"description\":\"updated\",\"stock\":8}")
        .when()
        .put(PATH + "/" + id)
        .then()
        .statusCode(200)
        .body("name", equalTo(updatedName))
        .body("description", equalTo("updated"))
        .body("stock", equalTo(8));
  }

  @Test
  public void testUpdateWithoutNameIsRejected() {
    int id = create(nextName(), 1);

    given()
        .contentType("application/json")
        .body("{\"stock\":8}")
        .when()
        .put(PATH + "/" + id)
        .then()
        .statusCode(422)
        .body("error", containsString("Product Name was not set"));
  }

  @Test
  public void testUpdateUnknownProductReturnsNotFound() {
    given()
        .contentType("application/json")
        .body("{\"name\":\"" + nextName() + "\",\"stock\":1}")
        .when()
        .put(PATH + "/999999")
        .then()
        .statusCode(404);
  }

  @Test
  public void testDeleteUnknownProductReturnsNotFound() {
    given().when().delete(PATH + "/999999").then().statusCode(404);
  }
}
