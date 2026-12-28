package com.github.cleanddd.integration;

import liquibase.integration.spring.SpringLiquibase;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.DefaultResourceLoader;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.containers.PostgreSQLContainer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Verifies the migration of the databases created by Hibernate, before Liquibase was introduced.
 */
public class LiquibaseMigrationIT {

    private static final PostgreSQLContainer<?> POSTGRES = AbstractPostgresIntegrationTest.POSTGRES;

    private static int databaseCount = 0;

    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        // new database for each test
        final String database = "migration_" + ++databaseCount;
        connect(POSTGRES.getDatabaseName()).execute("create database " + database);
        jdbcTemplate = connect(database);
    }

    @Test
    void testMigrate_EmptyDatabase() throws Exception {
        migrate();

        assertMigrated();
    }

    @Test
    void testMigrate_FirstHibernateSchema() throws Exception {
        createFirstHibernateSchema();
        insertData();

        migrate();

        assertMigrated();
        assertDataKept();
    }

    @Test
    void testMigrate_LastHibernateSchema() throws Exception {
        createFirstHibernateSchema();
        jdbcTemplate.execute("alter table course add column version integer default 0 not null");
        jdbcTemplate.execute("alter table course add constraint uk_course_title unique (title)");
        jdbcTemplate.execute("alter table student add constraint uk_student_full_name unique (full_name)");
        insertData();

        migrate();

        assertMigrated();
        assertDataKept();
    }

    @Test
    void testMigrate_ErrorIfDuplicateCourses() {
        createFirstHibernateSchema();
        jdbcTemplate.execute("insert into course (id, title) values (1, 'Algebra'), (2, 'Algebra')");

        assertThatThrownBy(this::migrate).hasMessageContaining("several rows with the same title");
    }

    @Test
    void testMigrate_ErrorIfDuplicateStudents() {
        createFirstHibernateSchema();
        jdbcTemplate.execute("insert into student values (1, 'Brad Pitt'), (2, 'Brad Pitt')");

        assertThatThrownBy(this::migrate).hasMessageContaining("several rows with the same full_name");
    }

    @Test
    void testMigrate_ErrorIfEnrollmentInUnknownCourse() {
        createFirstHibernateSchema();
        jdbcTemplate.execute("insert into student values (2, 'Brad Pitt')");
        jdbcTemplate.execute("insert into enrollment values (2, 99)");

        assertThatThrownBy(this::migrate).hasMessageContaining("courses which do not exist");
    }

    private void createFirstHibernateSchema() {
        jdbcTemplate.execute("create sequence hibernate_sequence start 1 increment 1");
        jdbcTemplate.execute("create table course (id int4 not null, number_of_students int4, title varchar(255), primary key (id))");
        jdbcTemplate.execute("create table student (id int4 not null, full_name varchar(255), primary key (id))");
        jdbcTemplate.execute("create table enrollment (student_id int4 not null, course_id int4)");
        jdbcTemplate.execute("alter table enrollment add constraint FKio7fsy3vhvfgv7c0gjk15nyk4 foreign key (student_id) references student");
    }

    private void insertData() {
        jdbcTemplate.execute("insert into course (id, title, number_of_students) values (1, 'Algebra', 1)");
        jdbcTemplate.execute("insert into student values (2, 'Brad Pitt')");
        jdbcTemplate.execute("insert into enrollment values (2, 1)");
    }

    private void assertDataKept() {
        assertThat(jdbcTemplate.queryForObject("select count(*) from course c join enrollment e on e.course_id = c.id" +
                " where c.title = 'Algebra' and c.number_of_students = 1 and c.version = 0", Integer.class)).isEqualTo(1);
    }

    private void assertMigrated() {
        assertThat(jdbcTemplate.queryForList("select conname::text from pg_constraint where contype = 'u'" +
                " and connamespace = 'public'::regnamespace", String.class))
                .containsExactlyInAnyOrder("uk_course_title", "uk_student_full_name");
        assertThat(jdbcTemplate.queryForList("select confrelid::regclass::text from pg_constraint where contype = 'f'" +
                " and conrelid = 'enrollment'::regclass", String.class))
                .containsExactlyInAnyOrder("student", "course");
    }

    private void migrate() throws Exception {
        final SpringLiquibase liquibase = new SpringLiquibase();
        liquibase.setDataSource(jdbcTemplate.getDataSource());
        liquibase.setChangeLog("classpath:/db/changelog/db.changelog.sql");
        liquibase.setResourceLoader(new DefaultResourceLoader());
        liquibase.afterPropertiesSet();
    }

    private JdbcTemplate connect(String database) {
        return new JdbcTemplate(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl().replace("/" + POSTGRES.getDatabaseName(), "/" + database),
                POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

}
