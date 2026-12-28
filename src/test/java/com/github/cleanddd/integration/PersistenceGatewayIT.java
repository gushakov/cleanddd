package com.github.cleanddd.integration;

import com.github.cleanddd.core.model.course.Course;
import com.github.cleanddd.core.model.enrollment.Enrollment;
import com.github.cleanddd.core.model.student.Student;
import com.github.cleanddd.core.port.db.EntityDoesNotExistError;
import com.github.cleanddd.core.port.db.PersistenceOperationsOutputPort;
import com.github.cleanddd.core.port.transaction.TransactionOperationsOutputPort;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class PersistenceGatewayIT extends AbstractPostgresIntegrationTest {

    @Autowired
    private PersistenceOperationsOutputPort persistenceOps;

    @Autowired
    private TransactionOperationsOutputPort txOps;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("truncate table enrollment, course, student");
    }

    @Test
    void testPersistAndObtainCourse() {
        final Integer id = persistenceOps.persist(Course.builder().title("Algebra").numberOfStudents(2).build());

        final Course course = persistenceOps.obtainCourseById(id);

        assertThat(course.getTitle()).isEqualTo("Algebra");
        assertThat(course.getNumberOfStudents()).isEqualTo(2);
        assertThat(persistenceOps.courseExistsWithTitle("Algebra")).isTrue();
        assertThat(persistenceOps.courseExistsWithTitle("Biology")).isFalse();
    }

    @Test
    void testPersistStudentWithEnrollments() {
        final Integer courseId = persistenceOps.persist(Course.builder().title("Algebra").build());
        final Integer studentId = persistenceOps.persist(Student.builder()
                .fullName("Brad Pitt").coursesIds(Set.of(courseId)).build());

        // courses IDs can be read outside of a transaction
        assertThat(persistenceOps.obtainStudentById(studentId).getCoursesIds()).containsOnly(courseId);
        assertThat(persistenceOps.studentExistsWithFullName("Brad Pitt")).isTrue();
        assertThat(persistenceOps.findEnrollments(studentId)).containsOnly(
                Enrollment.builder().courseId(courseId).courseTitle("Algebra").build());
    }

    @Test
    void testExists_WildcardsAreNotInterpreted() {
        persistenceOps.persist(Course.builder().title("Algebra").build());
        persistenceOps.persist(Student.builder().fullName("Brad Pitt").build());

        assertThat(persistenceOps.courseExistsWithTitle("Alg%")).isFalse();
        assertThat(persistenceOps.studentExistsWithFullName("Brad_Pitt")).isFalse();
    }

    @Test
    void testPersistCourse_ErrorIfModifiedConcurrently() {
        final Integer id = persistenceOps.persist(Course.builder().title("Algebra").build());

        assertThatThrownBy(() -> txOps.doInTransaction(() -> {
            final Course course = persistenceOps.obtainCourseById(id);
            inOtherThread(() -> txOps.doInTransaction(() ->
                    persistenceOps.persist(persistenceOps.obtainCourseById(id).enrollStudent())));
            persistenceOps.persist(course.enrollStudent());
        })).isInstanceOf(OptimisticLockingFailureException.class);

        assertThat(persistenceOps.obtainCourseById(id).getNumberOfStudents()).isEqualTo(1);
    }

    @Test
    void testPersist_ErrorIfSameTitleOrNameCreatedConcurrently() {
        assertThatThrownBy(() -> txOps.doInTransaction(() -> {
            assertThat(persistenceOps.courseExistsWithTitle("Algebra")).isFalse();
            inOtherThread(() -> persistenceOps.persist(Course.builder().title("Algebra").build()));
            persistenceOps.persist(Course.builder().title("Algebra").build());
        })).isInstanceOf(DataIntegrityViolationException.class)
                .hasCauseInstanceOf(ConstraintViolationException.class);

        assertThatThrownBy(() -> txOps.doInTransaction(() -> {
            assertThat(persistenceOps.studentExistsWithFullName("Brad Pitt")).isFalse();
            inOtherThread(() -> persistenceOps.persist(Student.builder().fullName("Brad Pitt").build()));
            persistenceOps.persist(Student.builder().fullName("Brad Pitt").build());
        })).isInstanceOf(DataIntegrityViolationException.class)
                .hasCauseInstanceOf(ConstraintViolationException.class);
    }

    private void inOtherThread(Runnable runnable) {
        CompletableFuture.runAsync(runnable).orTimeout(10, TimeUnit.SECONDS).join();
    }

    @Test
    void testObtain_ErrorIfEntityDoesNotExist() {
        assertThatThrownBy(() -> persistenceOps.obtainCourseById(-1))
                .isInstanceOf(EntityDoesNotExistError.class);
        assertThatThrownBy(() -> persistenceOps.obtainStudentById(-1))
                .isInstanceOf(EntityDoesNotExistError.class);
    }

}
