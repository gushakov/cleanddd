package com.github.cleanddd.integration.cucumber;

import com.fasterxml.jackson.databind.JsonNode;
import io.cucumber.java.fr.Alors;
import io.cucumber.java.fr.Etantdonné;
import io.cucumber.java.fr.Quand;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.web.client.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import static java.util.stream.Collectors.toList;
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
    private List<Integer> concurrentStatuses;

    @Etantdonné("un cours {string}")
    public void givenCourse(String title) {
        createCourse(title);
        courses.put(title, response.getBody().get("courseId").asInt());
    }

    @Etantdonné("un étudiant {string}")
    public void givenStudent(String fullName) {
        createStudent(fullName);
        students.put(fullName, response.getBody().get("studentId").asInt());
    }

    @Quand("je crée le cours {string}")
    public void createCourse(String title) {
        post("/create-course", Map.of("title", title));
    }

    @Quand("je crée l'étudiant {string}")
    public void createStudent(String fullName) {
        post("/create-student", Map.of("fullName", fullName));
    }

    @Quand("j'inscris {string} au cours {string}")
    public void enroll(String fullName, String title) {
        post("/enroll", Map.of("studentId", students.get(fullName), "courseId", courses.get(title)));
    }

    @Quand("j'inscris {string} à un cours inexistant")
    public void enrollInUnknownCourse(String fullName) {
        post("/enroll", Map.of("studentId", students.get(fullName), "courseId", UNKNOWN_ID));
    }

    @Quand("je crée un cours dont le titre compte {int} caractères")
    public void createCourseWithTitleOfLength(int length) {
        createCourse("a".repeat(length));
    }

    @Quand("je crée un étudiant dont le nom compte {int} caractères")
    public void createStudentWithNameOfLength(int length) {
        createStudent("a".repeat(length));
    }

    @Quand("j'envoie à {string} la requête {string}")
    public void postJson(String path, String json) {
        final HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_JSON);
        post(path, new HttpEntity<>(json, headers));
    }

    @Quand("{int} étudiants s'inscrivent en même temps au cours {string}")
    public void enrollConcurrently(int count, String title) {
        final List<Integer> ids = new ArrayList<>();
        for (int i = 0; i < count; i++) {
            givenStudent("Student " + i);
            ids.add(students.get("Student " + i));
        }

        final ExecutorService executor = Executors.newFixedThreadPool(count);
        try {
            final List<CompletableFuture<Integer>> calls = ids.stream()
                    .map(id -> CompletableFuture.supplyAsync(() -> restTemplate.postForEntity("/enroll",
                            Map.of("studentId", id, "courseId", courses.get(title)),
                            JsonNode.class).getStatusCodeValue(), executor))
                    .toList();
            concurrentStatuses = calls.stream().map(CompletableFuture::join).collect(toList());
        } finally {
            executor.shutdown();
        }
    }

    @Alors("chaque inscription est soit acceptée, soit refusée pour conflit")
    public void acceptedOrConflict() {
        assertThat(concurrentStatuses).contains(200).isSubsetOf(200, 409);
    }

    @Alors("le cours {string} compte autant d'étudiants que d'inscriptions acceptées")
    public void numberOfStudentsMatchesAccepted(String title) {
        final int accepted = Collections.frequency(concurrentStatuses, 200);
        numberOfStudents(title, accepted);
        assertThat(jdbcTemplate.queryForObject("select count(*) from enrollment", Integer.class))
                .isEqualTo(accepted);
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
