package com.urlshortener.validation;

import com.urlshortener.exception.ApplicationException;
import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class AliasValidator {
    private static final Pattern ALIAS_PATTERN = Pattern.compile("^[a-z0-9-]{1,50}$");
    private static final Pattern INPUT_PATTERN = Pattern.compile("^[a-zA-Z0-9-]{1,50}$");

    public String validateAndNormalize(String alias) {
        if (alias == null || alias.isBlank()) {
            throw new ApplicationException("INVALID_ALIAS", "Alias cannot be empty", 400);
        }

        if (!INPUT_PATTERN.matcher(alias).matches()) {
            throw new ApplicationException(
                "INVALID_ALIAS",
                "Alias must contain only alphanumeric characters and hyphens (max 50 chars)",
                400
            );
        }

        return normalize(alias);
    }

    public String normalize(String alias) {
        return alias.toLowerCase();
    }
}