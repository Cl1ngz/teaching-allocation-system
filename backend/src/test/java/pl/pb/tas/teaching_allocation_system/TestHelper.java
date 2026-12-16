package pl.pb.tas.teaching_allocation_system;

import java.util.concurrent.atomic.AtomicLong;

import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;

import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.hibernate.SessionFactory;
import org.hibernate.stat.Statistics;
import org.springframework.test.util.ReflectionTestUtils;

import pl.pb.tas.teaching_allocation_system.exceptions.ApplicationException;
import pl.pb.tas.teaching_allocation_system.exceptions.ErrorCode;
import pl.pb.tas.teaching_allocation_system.models.entities.BaseEntity;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Shared helpers for tests (SF-52). This is the only place that uses reflection to set
 * values the database normally fills in (id, version, computed columns).
 */
public final class TestHelper {

    // Starts above the small ids tests pick by hand (1L, 7L, 100L, ...), so the two never collide.
    private static final AtomicLong NEXT_ID = new AtomicLong(1_000);

    private TestHelper() {
    }

    /** Sets the id the database would generate on insert. */
    public static void setId(BaseEntity entity, Long id) {
        ReflectionTestUtils.setField(entity, "id", id);
    }

    /** Sets the id and returns the entity, for use in expressions. */
    public static <T extends BaseEntity> T withId(T entity, Long id) {
        setId(entity, id);
        return entity;
    }

    /** Sets the optimistic-lock version (Hibernate sets 0 on insert). */
    public static void setVersion(BaseEntity entity, Long version) {
        ReflectionTestUtils.setField(entity, "version", version);
    }

    /** A new id, unique within the test run. For tests that need distinct ids but not specific ones. */
    public static long nextId() {
        return NEXT_ID.incrementAndGet();
    }

    /**
     * Sets a value the database computes and the entity has no setter for, e.g.
     * {@code TeacherPensum.effectiveHours}. For the id and version use {@link #setId} and {@link #setVersion}.
     */
    public static void setDatabaseValue(Object entity, String field, Object value) {
        ReflectionTestUtils.setField(entity, field, value);
    }

    /** Writes pending changes to the database and empties the persistence context, so the next read hits the database. */
    public static void flushAndClear(EntityManager entityManager) {
        entityManager.flush();
        entityManager.clear();
    }

    /** Hibernate statistics, e.g. to count SQL statements. */
    public static Statistics statistics(EntityManagerFactory entityManagerFactory) {
        return entityManagerFactory.unwrap(SessionFactory.class).getStatistics();
    }

    /** The call fails with 409 CONFLICT and a message containing the given text. */
    public static void assertConflict(ThrowingCallable call, String message) {
        assertThatThrownBy(call)
                .isInstanceOf(ApplicationException.class)
                .hasMessageContaining(message)
                .extracting("errorCode").isEqualTo(ErrorCode.CONFLICT);
    }
}
