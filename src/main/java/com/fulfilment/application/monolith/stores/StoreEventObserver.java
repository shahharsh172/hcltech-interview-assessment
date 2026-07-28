package com.fulfilment.application.monolith.stores;

import jakarta.enterprise.context.ApplicationScoped;
import jakarta.enterprise.event.Observes;
import jakarta.enterprise.event.TransactionPhase;
import jakarta.inject.Inject;
import org.jboss.logging.Logger;

/**
 * Propagates store changes to the legacy system.
 *
 * Observers are bound to {@link TransactionPhase#AFTER_SUCCESS} so the legacy system is
 * only notified once the surrounding transaction has committed. Failures towards the
 * legacy system are logged and never rolled back into the caller, since the local
 * transaction is already committed at that point.
 */
@ApplicationScoped
public class StoreEventObserver {

  private static final Logger LOGGER = Logger.getLogger(StoreEventObserver.class.getName());

  @Inject
  LegacyStoreManagerGateway legacyStoreManagerGateway;

  public void onStoreCreated(
      @Observes(during = TransactionPhase.AFTER_SUCCESS) StoreCreatedEvent event) {
    LOGGER.info("Store created event received, syncing with legacy system: " + event.getStore().id);
    try {
      legacyStoreManagerGateway.createStoreOnLegacySystem(event.getStore());
    } catch (RuntimeException e) {
      LOGGER.errorf(e, "Failed to create store %s on the legacy system", event.getStore().id);
    }
  }

  public void onStoreUpdated(
      @Observes(during = TransactionPhase.AFTER_SUCCESS) StoreUpdatedEvent event) {
    LOGGER.info("Store updated event received, syncing with legacy system: " + event.getStore().id);
    try {
      legacyStoreManagerGateway.updateStoreOnLegacySystem(event.getStore());
    } catch (RuntimeException e) {
      LOGGER.errorf(e, "Failed to update store %s on the legacy system", event.getStore().id);
    }
  }
}
