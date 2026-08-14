package com.assessment.urlshortener.service;

import com.assessment.urlshortener.exception.ApplicationException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

class DestinationValidatorTest {

    private final DestinationValidator validator = new DestinationValidator();

    @Test
    void validate_whenHostIsPublicIp_doesNotThrow() {
        assertDoesNotThrow(() -> validator.validate("http://8.8.8.8/"));
    }

    @Test
    void validate_whenHostIsLoopback_throwsApplicationException() {
        assertThrows(ApplicationException.class, () -> validator.validate("http://127.0.0.1/"));
    }

    @Test
    void validate_whenHostIsRfc1918Private_throwsApplicationException() {
        assertThrows(ApplicationException.class, () -> validator.validate("http://10.0.0.5/"));
    }

    @Test
    void validate_whenHostIsLinkLocal_throwsApplicationException() {
        assertThrows(ApplicationException.class, () -> validator.validate("http://169.254.1.1/"));
    }

    @Test
    void validate_whenHostIsInternalTld_throwsApplicationException() {
        assertThrows(ApplicationException.class, () -> validator.validate("http://service.internal/"));
    }

    @Test
    void validate_whenUrlIsMalformed_throwsApplicationException() {
        assertThrows(ApplicationException.class, () -> validator.validate("not a url"));
    }
}
