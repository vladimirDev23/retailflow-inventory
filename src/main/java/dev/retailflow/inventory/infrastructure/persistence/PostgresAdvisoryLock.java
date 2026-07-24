package dev.retailflow.inventory.infrastructure.persistence;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.springframework.stereotype.Component;

@Component
public class PostgresAdvisoryLock {

    @PersistenceContext
    private EntityManager entityManager;

    public void acquire(String lockKey) {
        entityManager
                .createNativeQuery("select pg_advisory_xact_lock(hashtextextended(:lockKey, 0))")
                .setParameter("lockKey", lockKey)
                .getSingleResult();
    }
}

