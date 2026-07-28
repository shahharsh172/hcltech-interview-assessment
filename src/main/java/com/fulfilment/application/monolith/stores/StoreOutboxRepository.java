package com.fulfilment.application.monolith.stores;

import io.quarkus.hibernate.orm.panache.PanacheRepositoryBase;
import jakarta.enterprise.context.ApplicationScoped;
import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.List;

@ApplicationScoped
public class StoreOutboxRepository implements PanacheRepositoryBase<StoreOutboxEntry, String> {

  public List<String> findDueIds(LocalDateTime now, int batchSize) {
    return getEntityManager()
        .createQuery(
            "select e.id from StoreOutboxEntry e "
                + "where e.processedAt is null and e.nextAttemptAt <= :now order by e.createdAt",
            String.class)
        .setParameter("now", now)
        .setMaxResults(batchSize)
        .getResultList();
  }

  public StoreOutboxEntry findByIdForUpdate(String id) {
    return getEntityManager().find(StoreOutboxEntry.class, id, LockModeType.PESSIMISTIC_WRITE);
  }
}