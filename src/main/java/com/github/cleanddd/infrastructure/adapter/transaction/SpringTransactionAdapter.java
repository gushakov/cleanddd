package com.github.cleanddd.infrastructure.adapter.transaction;

import com.github.cleanddd.core.port.transaction.TransactionOperationsOutputPort;
import com.github.cleanddd.core.port.transaction.TransactionRunnableWithResult;
import com.github.cleanddd.core.port.transaction.TransactionRunnableWithoutResult;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import lombok.experimental.FieldDefaults;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.NoTransactionException;
import org.springframework.transaction.TransactionStatus;
import org.springframework.transaction.interceptor.TransactionInterceptor;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionTemplate;

/*
    References:
    ----------
    1.  Spring, TransactionTemplate: source code and JavaDoc
    2.  Spring transaction synchronization: https://azagorneanu.blogspot.com/2013/06/transaction-synchronization-callbacks.html
    3.  Do after commit with Spring transactions: https://stackoverflow.com/questions/15026142/creating-a-post-commit-when-using-transaction-in-spring
    4.  Rollback transaction: https://stackoverflow.com/a/23502214
    5.  Programmatic transactions with String, Baeldung: https://www.baeldung.com/spring-programmatic-transaction-management
    6.  Programmatic transactions with Spring, Spring documentation: https://docs.spring.io/spring-framework/reference/data-access/transaction/programmatic.html
 */

/**
 * Default implementation of {@linkplain TransactionOperationsOutputPort} using Spring's
 * transaction SPI.
 *
 * @see TransactionTemplate
 * @see TransactionInterceptor
 * @see TransactionSynchronizationManager
 */
@FieldDefaults(makeFinal = true, level = AccessLevel.PRIVATE)
@RequiredArgsConstructor
@Slf4j
@Service
public class SpringTransactionAdapter implements TransactionOperationsOutputPort {

    /*
        Status of the outermost transaction started by this adapter in the current thread.
        TransactionInterceptor only knows about transactions started through
        "@Transactional", not the ones started with a TransactionTemplate.
     */
    static ThreadLocal<TransactionStatus> CURRENT_STATUS = new ThreadLocal<>();

    TransactionTemplate transactionTemplate;

    @Qualifier("read-only")
    TransactionTemplate readOnlyTransactionTemplate;

    @Override
    public void rollback() {
        final TransactionStatus currentStatus = CURRENT_STATUS.get();
        if (currentStatus != null) {
            currentStatus.setRollbackOnly();
            log.debug("[Transaction] Will roll back current transaction");
            return;
        }

        // may still be in a transaction started through "@Transactional"
        try {
            TransactionInterceptor.currentTransactionStatus().setRollbackOnly();
            log.debug("[Transaction] Will roll back current transaction");
        } catch (NoTransactionException e) {
            // do nothing if not in transaction
        }
    }

    @Override
    public void doInTransaction(boolean readOnly, TransactionRunnableWithoutResult runnableWithoutResult) {
        log.debug("[Transaction] Executing runnable (without a result) in a transaction, read-only: {}", readOnly);
        if (readOnly) {
            readOnlyTransactionTemplate.executeWithoutResult(transactionStatus -> runWithStatus(transactionStatus, () -> {
                runnableWithoutResult.run();
                return null;
            }));
        } else {
            transactionTemplate.executeWithoutResult(transactionStatus -> runWithStatus(transactionStatus, () -> {
                runnableWithoutResult.run();
                return null;
            }));
        }
    }

    @Override
    public <R> R doInTransactionWithResult(boolean readOnly, TransactionRunnableWithResult<R> runnableWithResult) {
        log.debug("[Transaction] Executing runnable (with a result) in a transaction, read-only: {}", readOnly);
        if (readOnly) {
            return readOnlyTransactionTemplate.execute(transactionStatus -> runWithStatus(transactionStatus, runnableWithResult));
        } else {
            return transactionTemplate.execute(transactionStatus -> runWithStatus(transactionStatus, runnableWithResult));
        }
    }

    @Override
    public void doAfterCommit(TransactionRunnableWithoutResult runnableWithoutResult) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            // not in transaction, just execute the runnable
            log.debug("[Transaction] Not in transaction, executing runnable (without a result) from \"doAfterCommit\" directly");
            runnableWithoutResult.run();
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_COMMITTED) {
                    log.debug("[Transaction][After commit] Executing runnable (without a result) after commit");
                    runnableWithoutResult.run();
                }
            }
        });
    }

    @Override
    public void doAfterRollback(TransactionRunnableWithoutResult runnableWithoutResult) {
        if (!TransactionSynchronizationManager.isActualTransactionActive()) {
            // not in transaction, do not do anything
            log.debug("[Transaction] Not in transaction, will not do anything");
            return;
        }

        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == TransactionSynchronization.STATUS_ROLLED_BACK) {
                    log.debug("[Transaction][After rollback] Executing runnable (without a result) after rollback");
                    runnableWithoutResult.run();
                }
            }
        });
    }

    /*
        Makes the status available to "rollback()" while the runnable is executing. Nested calls
        join the outermost transaction, so its status is the one to keep.
     */
    private <R> R runWithStatus(TransactionStatus transactionStatus, TransactionRunnableWithResult<R> runnable) {
        if (CURRENT_STATUS.get() != null) {
            return runnable.run();
        }

        CURRENT_STATUS.set(transactionStatus);
        try {
            return runnable.run();
        } finally {
            CURRENT_STATUS.remove();
        }
    }

}
