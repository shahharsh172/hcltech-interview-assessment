package com.fulfilment.application.monolith.warehouses.adapters.restapi;

import jakarta.ws.rs.container.ContainerRequestContext;
import jakarta.ws.rs.container.ContainerResponseContext;
import jakarta.ws.rs.container.ContainerResponseFilter;
import jakarta.ws.rs.ext.Provider;

/**
 * The generated contract interface returns a bean rather than {@code Response}, so Quarkus uses
 * 200 by default. This adapter filter applies the OpenAPI-declared 201 to only POST /warehouse.
 */
@Provider
public class WarehouseCreatedResponseFilter implements ContainerResponseFilter {

  @Override
  public void filter(
      ContainerRequestContext request, ContainerResponseContext response) {
    String path = request.getUriInfo().getPath().replaceAll("^/+|/+$", "");
    if ("POST".equals(request.getMethod())
        && "warehouse".equals(path)
        && response.getStatus() == 200) {
      response.setStatus(201);
    }
  }
}