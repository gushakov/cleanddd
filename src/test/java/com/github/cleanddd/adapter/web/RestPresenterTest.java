package com.github.cleanddd.adapter.web;

import com.github.cleanddd.core.model.InvalidDomainEntityError;
import com.github.cleanddd.core.port.db.EntityDoesNotExistError;
import com.github.cleanddd.core.usecase.InvalidInputError;
import com.github.cleanddd.infrastructure.adapter.web.enrollstudent.EnrollStudentPresenter;
import org.hibernate.exception.ConstraintViolationException;
import org.hibernate.exception.DataException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.mock.web.MockHttpServletResponse;

import java.sql.SQLException;

import static org.assertj.core.api.Assertions.assertThat;

public class RestPresenterTest {

    @Test
    void testPresentError_ConflictIfModifiedConcurrently() {
        assertThat(statusFor(new OptimisticLockingFailureException("stale"))).isEqualTo(409);
        assertThat(statusFor(new DataIntegrityViolationException("duplicate",
                new ConstraintViolationException("duplicate", new SQLException(), "uk")))).isEqualTo(409);
    }

    @Test
    void testPresentError_OtherErrors() {
        assertThat(statusFor(new EntityDoesNotExistError("unknown"))).isEqualTo(404);
        assertThat(statusFor(new InvalidDomainEntityError("empty"))).isEqualTo(400);
        assertThat(statusFor(new InvalidInputError("missing"))).isEqualTo(400);
        assertThat(statusFor(new DataIntegrityViolationException("too long",
                new DataException("too long", new SQLException())))).isEqualTo(500);
        assertThat(statusFor(new IllegalStateException("other"))).isEqualTo(500);
    }

    private int statusFor(Exception e) {
        final MockHttpServletResponse response = new MockHttpServletResponse();
        new EnrollStudentPresenter(response, new MappingJackson2HttpMessageConverter()).presentError(e);
        return response.getStatus();
    }
}
