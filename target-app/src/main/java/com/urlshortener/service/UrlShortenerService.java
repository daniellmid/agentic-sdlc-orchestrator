package com.urlshortener.service;

import com.urlshortener.entity.UrlMapping;
import com.urlshortener.dto.ShortenRequest;
import com.urlshortener.dto.ShortenResponse;
import com.urlshortener.dto.StatsResponse;
import com.urlshortener.repository.UrlMappingRepository;
import com.urlshortener.exception.ApplicationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.regex.Pattern;

@Service
public class UrlShortenerService {
    private static final String BASE62_CHARS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final int SHORT_CODE_LENGTH = 7;
    private static final int MAX_COLLISION_RETRIES = 5;
    private static final Pattern URL_PATTERN = Pattern.compile(
        "^https?://[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}(/.*)?$"
    );
    
    private final UrlMappingRepository repository;
    private final SecureRandom secureRandom;

    public UrlShortenerService(UrlMappingRepository repository) {
        this.repository = repository;
        this.secureRandom = new SecureRandom();
    }

    @Transactional
    public ShortenResponse shortenUrl(ShortenRequest request) {
        if (!isValidUrl(request.getUrl())) {
            throw new ApplicationException("Invalid URL format", 400);
        }

        String shortCode = generateUniqueShortCode();
        
        UrlMapping mapping = new UrlMapping();
        mapping.setShortCode(shortCode);
        mapping.setOriginalUrl(request.getUrl());
        mapping.setAccessCount(0L);
        mapping.setCreatedAt(Instant.now());
        
        repository.save(mapping);
        
        return new ShortenResponse(buildShortUrl(shortCode), shortCode);
    }

    @Transactional
    public String getOriginalUrl(String shortCode) {
        UrlMapping mapping = repository.findByShortCode(shortCode)
            .orElseThrow(() -> new ApplicationException("Short code not found", 404));
        
        mapping.setAccessCount(mapping.getAccessCount() + 1);
        mapping.setLastAccessedAt(Instant.now());
        repository.save(mapping);
        
        return mapping.getOriginalUrl();
    }

    @Transactional(readOnly = true)
    public StatsResponse getStats(String shortCode) {
        UrlMapping mapping = repository.findByShortCode(shortCode)
            .orElseThrow(() -> new ApplicationException("Short code not found", 404));
        
        return new StatsResponse(
            mapping.getShortCode(),
            mapping.getOriginalUrl(),
            mapping.getAccessCount(),
            mapping.getCreatedAt(),
            mapping.getLastAccessedAt()
        );
    }

    private String generateUniqueShortCode() {
        for (int attempt = 0; attempt < MAX_COLLISION_RETRIES; attempt++) {
            String shortCode = generateShortCode();
            if (!repository.findByShortCode(shortCode).isPresent()) {
                return shortCode;
            }
        }
        throw new ApplicationException("Failed to generate unique short code", 500);
    }

    private String generateShortCode() {
        long randomValue = secureRandom.nextLong() & Long.MAX_VALUE;
        StringBuilder sb = new StringBuilder(SHORT_CODE_LENGTH);
        
        for (int i = 0; i < SHORT_CODE_LENGTH; i++) {
            sb.append(BASE62_CHARS.charAt((int)(randomValue % 62)));
            randomValue /= 62;
        }
        
        return sb.toString();
    }

    private boolean isValidUrl(String url) {
        return url != null && URL_PATTERN.matcher(url).matches();
    }

    private String buildShortUrl(String shortCode) {
        return "http://localhost:8080/" + shortCode;
    }
}