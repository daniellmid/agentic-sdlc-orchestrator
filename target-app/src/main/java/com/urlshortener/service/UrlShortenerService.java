package com.urlshortener.service;

import com.urlshortener.entity.UrlMapping;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.UrlMappingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.Instant;

@Service
@RequiredArgsConstructor
public class UrlShortenerService {
    
    private static final String ALPHANUMERIC = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
    private static final int SHORT_CODE_LENGTH = 6;
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final int MAX_RETRIES = 10;
    
    private final UrlMappingRepository urlMappingRepository;
    
    @Transactional
    public UrlMapping shortenUrl(String originalUrl) {
        return urlMappingRepository.findByOriginalUrl(originalUrl)
            .orElseGet(() -> createNewMapping(originalUrl));
    }
    
    @Transactional
    public UrlMapping resolveShortCode(String shortCode) {
        UrlMapping mapping = urlMappingRepository.findByShortCode(shortCode)
            .orElseThrow(() -> new ApplicationException("Short code not found: " + shortCode, 404));
        
        mapping.setClickCount(mapping.getClickCount() + 1);
        mapping.setLastAccessedAt(Instant.now());
        return urlMappingRepository.save(mapping);
    }
    
    @Transactional(readOnly = true)
    public UrlMapping getStats(String shortCode) {
        return urlMappingRepository.findByShortCode(shortCode)
            .orElseThrow(() -> new ApplicationException("Short code not found: " + shortCode, 404));
    }
    
    private UrlMapping createNewMapping(String originalUrl) {
        for (int attempt = 0; attempt < MAX_RETRIES; attempt++) {
            String shortCode = generateShortCode();
            if (!urlMappingRepository.existsByShortCode(shortCode)) {
                UrlMapping mapping = UrlMapping.builder()
                    .shortCode(shortCode)
                    .originalUrl(originalUrl)
                    .build();
                return urlMappingRepository.save(mapping);
            }
        }
        throw new ApplicationException("Failed to generate unique short code after " + MAX_RETRIES + " attempts", 500);
    }
    
    private String generateShortCode() {
        StringBuilder sb = new StringBuilder(SHORT_CODE_LENGTH);
        for (int i = 0; i < SHORT_CODE_LENGTH; i++) {
            sb.append(ALPHANUMERIC.charAt(RANDOM.nextInt(ALPHANUMERIC.length())));
        }
        return sb.toString();
    }
}