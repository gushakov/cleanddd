package com.github.cleanddd.infrastructure.adapter.web;

import com.github.cleanddd.core.model.InvalidDomainEntityError;
import com.github.cleanddd.core.port.ErrorHandlingPresenterOutputPort;
import com.github.cleanddd.core.port.db.EntityDoesNotExistError;
import com.github.cleanddd.core.usecase.InvalidInputError;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.converter.json.MappingJackson2HttpMessageConverter;
import org.springframework.http.server.DelegatingServerHttpResponse;
import org.springframework.http.server.ServletServerHttpResponse;

import javax.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Map;

// copied from https://github.com/gushakov/clean-rest

@RequiredArgsConstructor
@Slf4j
public abstract class AbstractRestPresenter implements ErrorHandlingPresenterOutputPort {

    private final HttpServletResponse httpServletResponse;
    private final MappingJackson2HttpMessageConverter jacksonConverter;

    /**
     * Uses {@linkplain MappingJackson2HttpMessageConverter} of this presenter to
     * serialize {@code content} and write it to current HTTP response. Subclasses
     * (concrete presenters) must catch all exceptions thrown from this method.
     *
     * @param content any object which can be serialized to JSON
     * @param <T>     any type
     * @throws RuntimeException if {@code content} cannot be serialized
     */
    protected <T> void presentOk(T content) {

        final DelegatingServerHttpResponse httpOutputMessage =
                new DelegatingServerHttpResponse(new ServletServerHttpResponse(httpServletResponse));

        httpOutputMessage.setStatusCode(HttpStatus.OK);

        try {
            jacksonConverter.write(content, MediaType.APPLICATION_JSON, httpOutputMessage);
        } catch (IOException e) {
            // not propagating a technical error back to use case
            // to avoid an error handling loop
            log.error(e.getMessage(), e);
        }

    }

    @Override
    public void presentError(Exception e) {

        /*
            Point of interest
            -----------------
            We can simulate an error in presentation to see how transactional
            demarcation works.
            For example, using "int t = 1/0;".
         */

        try {
            final DelegatingServerHttpResponse httpOutputMessage =
                    new DelegatingServerHttpResponse(new ServletServerHttpResponse(httpServletResponse));

            String message = String.valueOf(e.getMessage());
            if (isConflict(e)) {
                httpOutputMessage.setStatusCode(HttpStatus.CONFLICT);
                message = "Conflict with a concurrent modification, please try again";
            } else if (e instanceof EntityDoesNotExistError) {
                httpOutputMessage.setStatusCode(HttpStatus.NOT_FOUND);
            } else if (e instanceof InvalidDomainEntityError || e instanceof InvalidInputError) {
                httpOutputMessage.setStatusCode(HttpStatus.BAD_REQUEST);
            } else {
                httpOutputMessage.setStatusCode(HttpStatus.INTERNAL_SERVER_ERROR);
            }

            jacksonConverter.write(Map.of("error", message),
                    MediaType.APPLICATION_JSON, httpOutputMessage);
        } catch (IOException ex) {
            // not propagating a technical error back to use case
            // to avoid an error handling loop
            log.error(ex.getMessage(), ex);
        }

    }

    /*
        These errors are raised when the transaction is committed, if another transaction has
        modified the same aggregate or has just created one with the same title or name.
     */
    private boolean isConflict(Exception e) {
        return e instanceof OptimisticLockingFailureException
                || (e instanceof DataIntegrityViolationException
                && e.getCause() instanceof ConstraintViolationException);
    }

}
