package com.github.cleanddd.integration;

import com.github.cleanddd.core.model.course.Course;
import com.github.cleanddd.core.model.enrollment.Enrollment;
import com.github.cleanddd.core.model.student.Student;
import com.github.cleanddd.core.port.db.EntityDoesNotExistError;
import com.github.cleanddd.core.port.db.PersistenceOperationsOutputPort;
import com.github.cleanddd.core.port.transaction.TransactionOperationsOutputPort;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.Set;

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

        // courses IDs are loaded lazily, they must be read in a transaction, as in the use cases
        txOps.doInTransaction(true, () ->
                assertThat(persistenceOps.obtainStudentById(studentId).getCoursesIds()).containsOnly(courseId));
        assertThat(persistenceOps.studentExistsWithFullName("Brad Pitt")).isTrue();
        assertThat(persistenceOps.findEnrollments(studentId)).containsOnly(
                Enrollment.builder().courseId(courseId).courseTitle("Algebra").build());
    }

    @Test
    void testObtain_ErrorIfEntityDoesNotExist() {
        assertThatThrownBy(() -> persistenceOps.obtainCourseById(-1))
                .isInstanceOf(EntityDoesNotExistError.class);
        assertThatThrownBy(() -> persistenceOps.obtainStudentById(-1))
                .isInstanceOf(EntityDoesNotExistError.class);
    }

}
