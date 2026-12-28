package com.github.cleanddd.integration.cucumber;

import com.github.cleanddd.core.model.course.Course;
import com.github.cleanddd.core.port.db.PersistenceOperationsOutputPort;
import com.github.cleanddd.core.port.transaction.TransactionOperationsOutputPort;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Quand;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

public class TransactionSteps {

    private static final String AFTER_COMMIT = "après commit";
    private static final String AFTER_ROLLBACK = "après annulation";

    @Autowired
    private TransactionOperationsOutputPort txOps;

    @Autowired
    private PersistenceOperationsOutputPort persistenceOps;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final List<String> callbacks = new ArrayList<>();
    private Throwable error;

    @Quand("une transaction crée le cours {string}")
    public void createInTransaction(String title) {
        execute(() -> txOps.doInTransaction(() -> createCourse(title)));
    }

    @Quand("une transaction crée le cours {string} puis demande son annulation")
    public void createThenRollback(String title) {
        execute(() -> txOps.doInTransaction(() -> {
            createCourse(title);
            txOps.rollback();
        }));
    }

    @Quand("une transaction avec résultat crée le cours {string} puis demande son annulation")
    public void createWithResultThenRollback(String title) {
        execute(() -> txOps.doInTransactionWithResult(() -> {
            createCourse(title);
            txOps.rollback();
            return title;
        }));
    }

    @Quand("une transaction crée le cours {string} et une transaction imbriquée demande l'annulation")
    public void createThenRollbackFromNested(String title) {
        execute(() -> txOps.doInTransaction(() -> {
            createCourse(title);
            txOps.doInTransaction(txOps::rollback);
        }));
    }

    @Quand("une transaction crée le cours {string} puis échoue")
    public void createThenFail(String title) {
        execute(() -> txOps.doInTransaction(() -> {
            createCourse(title);
            throw new IllegalStateException("Simulated error");
        }));
    }

    @Quand("les actions différées sont enregistrées hors transaction")
    public void registerCallbacksOutsideTransaction() {
        execute(this::registerCallbacks);
    }

    @Alors("le cours {string} est enregistré")
    public void courseIsSaved(String title) {
        assertThat(countCourses(title)).isEqualTo(1);
    }

    @Alors("le cours {string} n'est pas enregistré")
    public void courseIsNotSaved(String title) {
        assertThat(countCourses(title)).isZero();
    }

    @Alors("seule l'action {string} est exécutée")
    public void onlyCallbackExecuted(String callback) {
        assertThat(callbacks).containsExactly(callback);
    }

    @Alors("aucune erreur n'est levée")
    public void noError() {
        assertThat(error).isNull();
    }

    @Alors("une erreur est levée")
    public void someError() {
        assertThat(error).isInstanceOf(IllegalStateException.class).hasMessage("Simulated error");
    }

    private void execute(Runnable runnable) {
        error = catchThrowable(runnable::run);
    }

    private void createCourse(String title) {
        registerCallbacks();
        persistenceOps.persist(Course.builder().title(title).build());
        // this query forces the insert to be sent to the database, so there is
        // really something to roll back
        assertThat(persistenceOps.courseExistsWithTitle(title)).isTrue();
    }

    private void registerCallbacks() {
        txOps.doAfterCommit(() -> callbacks.add(AFTER_COMMIT));
        txOps.doAfterRollback(() -> callbacks.add(AFTER_ROLLBACK));
    }

    private Integer countCourses(String title) {
        return jdbcTemplate.queryForObject("select count(*) from course where title = ?", Integer.class, title);
    }

}
