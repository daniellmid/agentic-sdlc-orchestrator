package com.assessment.urlshortener.exception;

import java.io.Serializable;

/**
 * The only exception type thrown deliberately from the service layer.
 * The global handler maps it to an {@code Error} response; nothing else in
 * the codebase constructs a {@code ResponseEntity} for an error case.
 */
public class ApplicationException extends RuntimeException implements Serializable {

    private final int httpCode;
    private final String httpStatus;
    private final String httpMessage;
    private final transient Object details;

    public ApplicationException(int httpCode, String httpStatus, String httpMessage, Object details) {
        super(httpMessage);
        this.httpCode = httpCode;
        this.httpStatus = httpStatus;
        this.httpMessage = httpMessage;
        this.details = details;
    }

    public int getHttpCode() {
        return httpCode;
    }

    public String getHttpStatus() {
        return httpStatus;
    }

    public String getHttpMessage() {
        return httpMessage;
    }

    public Object getDetails() {
        return details;
    }
}
