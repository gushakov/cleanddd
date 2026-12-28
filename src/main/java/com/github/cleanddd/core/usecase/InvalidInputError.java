package com.github.cleanddd.core.usecase;

import com.github.cleanddd.core.GenericEnrollmentError;

/**
 * Raised when a use case is called without some required input.
 */
public class InvalidInputError extends GenericEnrollmentError {
    public InvalidInputError(String message) {
        super(message);
    }
}
