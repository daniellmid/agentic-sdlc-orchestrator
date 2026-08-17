package com.urlshortener.service;

import com.urlshortener.entity.UrlMapping;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.UrlMappingRepository;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.Base64;

@Service
public class UrlShortenerService {
    private final UrlMappingRepository urlMappingRepository;

    public UrlShortenerService(UrlMappingRepository urlMappingRepository) {
        this.urlMappingRepository = urlMappingRepository;
    }

    @Cacheable(value = "urlMappings", key = "#shortCode")
    @Transactional(readOnly = true)
    public String getOriginalUrl(String shortCode) {
        UrlMapping mapping = urlMappingRepository.findByShortCode(shortCode)
                .orElseThrow(() -> new ApplicationException("Short code not found: " + shortCode));
        
        urlMappingRepository.incrementAccessCount(shortCode);
        
        return mapping.getOriginalUrl();
    }

    @CacheEvict(value = "urlMappings", key = "#result.shortCode")
    @Transactional
    public UrlMapping createShortUrl(String originalUrl) {
        if (originalUrl == null || originalUrl.trim().isEmpty()) {
            throw new ApplicationException("Original URL cannot be empty");
        }

        String shortCode = generateShortCode(originalUrl);
        
        if (urlMappingRepository.findByShortCode(shortCode).isPresent()) {
            throw new ApplicationException("Short code collision occurred, please retry");
        }

        UrlMapping mapping = new UrlMapping();
        mapping.setShortCode(shortCode);
        mapping.setOriginalUrl(originalUrl);
        mapping.setCreatedAt(LocalDateTime.now());
        mapping.setAccessCount(0L);

        return urlMappingRepository.save(mapping);
    }

    private String generateShortCode(String url) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest((url + System.nanoTime()).getBytes());
            return Base64.getUrlEncoder().encodeToString(hash).substring(0, 8);
        } catch (NoSuchAlgorithmException e) {
            throw new ApplicationException("Failed to generate short code", e);
        }
    }
}
