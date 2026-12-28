package com.github.cleanddd.adapter.transaction;

import com.github.cleanddd.infrastructure.adapter.transaction.SpringTransactionAdapter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class SpringTransactionAdapterTest {

    private final List<String> events = new ArrayList<>();

    private SpringTransactionAdapter txOps;

    @BeforeEach
    void setUp() {
        final RecordingTransactionManager txManager = new RecordingTransactionManager();
        final TransactionTemplate readOnlyTemplate = new TransactionTemplate(txManager);
        readOnlyTemplate.setReadOnly(true);
        txOps = new SpringTransactionAdapter(new TransactionTemplate(txManager), readOnlyTemplate);
    }

    @Test
    void testRollback_RollsBackCurrentTransaction() {
        txOps.doInTransaction(() -> {
            txOps.doAfterCommit(() -> events.add("after commit"));
            txOps.doAfterRollback(() -> events.add("after rollback"));
            txOps.rollback();
        });

        assertThat(events).containsExactly("rollback", "after rollback");
    }

    @Test
    void testRollback_RollsBackTransactionWithResult() {
        final String result = txOps.doInTransactionWithResult(true, () -> {
            txOps.rollback();
            return "result";
        });

        assertThat(result).isEqualTo("result");
        assertThat(events).containsExactly("rollback");
    }

    @Test
    void testRollback_FromNestedCallRollsBackOutermostTransaction() {
        txOps.doInTransaction(() -> {
            txOps.doInTransaction(txOps::rollback);
            events.add("still in outer");
        });

        assertThat(events).containsExactly("still in outer", "rollback");
    }

    @Test
    void testRollback_DoesNotAffectNextTransaction() {
        txOps.doInTransaction(txOps::rollback);
        txOps.doInTransaction(() -> {
        });

        assertThat(events).containsExactly("rollback", "commit");
    }

    @Test
    void testRollback_DoesNothingOutsideTransaction() {
        txOps.rollback();

        assertThat(events).isEmpty();
    }

    @Test
    void testDoAfterRollback_DoesNothingOutsideTransaction() {
        txOps.doAfterRollback(() -> events.add("after rollback"));

        assertThat(events).isEmpty();
    }

    @Test
    void testDoAfterRollback_DoesNothingAfterCommit() {
        txOps.doInTransaction(() -> txOps.doAfterRollback(() -> events.add("after rollback")));

        assertThat(events).containsExactly("commit");
    }

    /**
     * Records commits and rollbacks, does not need any database.
     */
    private class RecordingTransactionManager extends AbstractPlatformTransactionManager {

        private boolean active;

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected boolean isExistingTransaction(Object transaction) {
            return active;
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            active = true;
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            events.add("commit");
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            events.add("rollback");
        }

        @Override
        protected void doSetRollbackOnly(DefaultTransactionStatus status) {
            throw new UnsupportedOperationException("Outermost transaction should have been marked directly");
        }

        @Override
        protected void doCleanupAfterCompletion(Object transaction) {
            active = false;
        }
    }
}
