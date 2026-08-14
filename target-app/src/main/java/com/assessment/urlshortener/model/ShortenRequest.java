package com.assessment.urlshortener.model;

import com.assessment.urlshortener.constants.ServiceConstants;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The inbound URL is untrusted input. Scheme is allowlisted to http/https
 * only, which rejects {@code javascript:}, {@code data:}, and {@code file:}
 * by construction — there is no path through this pattern that admits them.
 */
public record ShortenRequest(
        @NotBlank(message = ServiceConstants.URL_BLANK_MESSAGE)
        @Pattern(regexp = ServiceConstants.URL_SCHEME_PATTERN, message = ServiceConstants.URL_SCHEME_MESSAGE)
        @Size(max = ServiceConstants.MAX_URL_LENGTH, message = ServiceConstants.URL_SIZE_MESSAGE)
        String url
) {
}
