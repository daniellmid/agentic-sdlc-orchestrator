package com.urlshortener.service;

import com.urlshortener.exception.ApplicationException;
import com.urlshortener.model.ShortenedUrl;
import com.urlshortener.repository.UrlRepository;
import com.urlshortener.validation.AliasValidator;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class UrlShortenerService {
    private final UrlRepository urlRepository;
    private final AliasValidator aliasValidator;

    public UrlShortenerService(UrlRepository urlRepository, AliasValidator aliasValidator) {
        this.urlRepository = urlRepository;
        this.aliasValidator = aliasValidator;
    }

    @Transactional
    public ShortenedUrl createShortUrl(String originalUrl, String customAlias, Instant expiresAt) {
        String alias = resolveAlias(customAlias);
        
        if (urlRepository.existsByAliasIgnoreCase(alias)) {
            throw new ApplicationException("ALIAS_EXISTS", "Alias '" + alias + "' already exists", 409);
        }

        ShortenedUrl shortenedUrl = new ShortenedUrl();
        shortenedUrl.setOriginalUrl(originalUrl);
        shortenedUrl.setAlias(alias);
        shortenedUrl.setExpiresAt(expiresAt);
        shortenedUrl.setCreatedAt(Instant.now());

        return urlRepository.save(shortenedUrl);
    }

    @Transactional(readOnly = true)
    public String resolveAndRedirect(String alias) {
        String normalizedAlias = aliasValidator.normalize(alias);
        
        ShortenedUrl shortenedUrl = urlRepository.findByAliasIgnoreCase(normalizedAlias)
            .orElseThrow(() -> new ApplicationException("NOT_FOUND", "Alias not found", 404));

        if (shortenedUrl.getExpiresAt() != null && shortenedUrl.getExpiresAt().isBefore(Instant.now())) {
            throw new ApplicationException(
                "LINK_EXPIRED",
                "This shortened link expired on " + shortenedUrl.getExpiresAt(),
                410,
                shortenedUrl.getExpiresAt()
            );
        }

        return shortenedUrl.getOriginalUrl();
    }

    private String resolveAlias(String customAlias) {
        if (customAlias != null && !customAlias.isBlank()) {
            return aliasValidator.validateAndNormalize(customAlias);
        }
        return generateRandomAlias();
    }

    private String generateRandomAlias() {
        String alias;
        int maxAttempts = 10;
        int attempt = 0;
        
        do {
            alias = UUID.randomUUID().toString().substring(0, 8);
            attempt++;
            if (attempt > maxAttempts) {
                throw new ApplicationException("GENERATION_FAILED", "Failed to generate unique alias", 500);
            }
        } while (urlRepository.existsByAliasIgnoreCase(alias));
        
        return alias;
    }
}