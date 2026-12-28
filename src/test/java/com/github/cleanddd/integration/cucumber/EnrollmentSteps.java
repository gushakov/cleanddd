package com.github.cleanddd.integration.cucumber;

import com.fasterxml.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class EnrollmentSteps {

    private static final int UNKNOWN_ID = -1;

    @Autowired
    private TestRestTemplate restTemplate;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private final Map<String, Integer> courses = new HashMap<>();
    private final Map<String, Integer> students = new HashMap<>();
    private ResponseEntity<JsonNode> response;

    @Etantdonné("un cours {string}")
    public void givenCourse(String title) {
        createCourse(title);
        courses.put(title, response.getBody().get("courseId").asInt());
    }

    @Etantdonné("un étudiant {string}")
    public void givenStudent(String fullName) {
        post("/create-student", Map.of("fullName", fullName));
        students.put(fullName, response.getBody().get("studentId").asInt());
    }

    @Quand("je crée le cours {string}")
    public void createCourse(String title) {
        post("/create-course", Map.of("title", title));
    }

    @Quand("j'inscris {string} au cours {string}")
    public void enroll(String fullName, String title) {
        post("/enroll", Map.of("studentId", students.get(fullName), "courseId", courses.get(title)));
    }

    @Quand("j'inscris {string} à un cours inexistant")
    public void enrollInUnknownCourse(String fullName) {
        post("/enroll", Map.of("studentId", students.get(fullName), "courseId", UNKNOWN_ID));
    }

    @Alors("la réponse a le statut {int}")
    public void responseStatus(int status) {
        assertThat(response.getStatusCodeValue()).isEqualTo(status);
    }

    @Alors("la réponse contient une erreur")
    public void responseHasError() {
        assertThat(response.getBody().path("error").asText()).isNotBlank();
    }

    @Alors("la réponse indique que le cours existe déjà")
    public void courseExistsAlready() {
        assertThat(response.getBody().path("existsAlready").asBoolean()).isTrue();
    }

    @Alors("{string} est inscrit aux cours suivants :")
    public void enrolledIn(String fullName, List<String> titles) {
        post("/enrollments", Map.of("studentId", students.get(fullName)));
        assertThat(response.getBody().findValuesAsText("courseTitle"))
                .containsExactlyInAnyOrderElementsOf(titles);
    }

    @Alors("aucune inscription n'est enregistrée")
    public void noEnrollments() {
        assertThat(jdbcTemplate.queryForObject("select count(*) from enrollment", Integer.class)).isZero();
    }

    @Alors("le cours {string} compte {int} étudiant(s)")
    public void numberOfStudents(String title, int expected) {
        assertThat(jdbcTemplate.queryForObject("select number_of_students from course where id = ?",
                Integer.class, courses.get(title))).isEqualTo(expected);
    }

    private void post(String path, Object body) {
        response = restTemplate.postForEntity(path, body, JsonNode.class);
    }

}
