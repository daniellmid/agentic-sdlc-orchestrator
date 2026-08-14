package com.assessment.urlshortener.constants;

/** Non-instantiable holder for shared configuration and user-facing message strings. */
public final class ServiceConstants {

    private ServiceConstants() {
    }

    public static final String URL_SCHEME_PATTERN = "^(https?)://.+$";
    public static final int MAX_URL_LENGTH = 2048;

    public static final int SHORT_CODE_LENGTH = 7;
    public static final int SHORT_CODE_BYTE_LENGTH = 8;
    public static final int MAX_CODE_GENERATION_ATTEMPTS = 10;
    public static final String BASE62_ALPHABET =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";

    public static final String URL_BLANK_MESSAGE = "url must not be blank";
    public static final String URL_SCHEME_MESSAGE = "url must use the http or https scheme";
    public static final String URL_SIZE_MESSAGE = "url must not exceed " + MAX_URL_LENGTH + " characters";

    public static final String INVALID_URL_MESSAGE = "The provided URL could not be resolved";
    public static final String DESTINATION_NOT_ALLOWED_MESSAGE = "The destination address is not allowed";
    public static final String CODE_NOT_FOUND_MESSAGE = "No short URL found for the given code";
    public static final String CODE_GENERATION_FAILED_MESSAGE =
            "Failed to generate a unique short code after multiple attempts";
    public static final String VALIDATION_FAILED_MESSAGE = "Validation failed";
    public static final String UNEXPECTED_ERROR_MESSAGE = "An unexpected error occurred";
}
