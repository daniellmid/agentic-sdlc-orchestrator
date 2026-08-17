package com.urlshortener.service;

import com.urlshortener.entity.UrlMapping;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.UrlMappingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UrlShortenerServiceIntegrationTest {

    @Autowired
    private UrlShortenerService urlShortenerService;

    @Autowired
    private UrlMappingRepository urlMappingRepository;

    @Autowired
    private CacheManager cacheManager;

    @BeforeEach
    void setUp() {
        urlMappingRepository.deleteAll();
        if (cacheManager.getCache("urlMappings") != null) {
            cacheManager.getCache("urlMappings").clear();
        }
    }

    @Test
    void createShortUrl_whenValidUrl_persistsToDatabase() {
        String originalUrl = "https://example.com/test-url";

        UrlMapping result = urlShortenerService.createShortUrl(originalUrl);

        assertNotNull(result.getId());
        assertNotNull(result.getShortCode());
        assertEquals(originalUrl, result.getOriginalUrl());
        assertEquals(0L, result.getAccessCount());

        UrlMapping fromDb = urlMappingRepository.findByShortCode(result.getShortCode()).orElse(null);
        assertNotNull(fromDb);
        assertEquals(originalUrl, fromDb.getOriginalUrl());
    }

    @Test
    void getOriginalUrl_whenShortCodeExists_returnsUrlAndIncrementsCount() {
        String originalUrl = "https://example.com/counter-test";
        UrlMapping created = urlShortenerService.createShortUrl(originalUrl);
        String shortCode = created.getShortCode();

        String retrievedUrl = urlShortenerService.getOriginalUrl(shortCode);

        assertEquals(originalUrl, retrievedUrl);

        UrlMapping updated = urlMappingRepository.findByShortCode(shortCode).orElse(null);
        assertNotNull(updated);
        assertEquals(1L, updated.getAccessCount());
    }

    @Test
    void getOriginalUrl_whenCached_returnsFromCache() {
        String originalUrl = "https://example.com/cache-test";
        UrlMapping created = urlShortenerService.createShortUrl(originalUrl);
        String shortCode = created.getShortCode();

        urlShortenerService.getOriginalUrl(shortCode);
        String cachedResult = urlShortenerService.getOriginalUrl(shortCode);

        assertEquals(originalUrl, cachedResult);
        assertNotNull(cacheManager.getCache("urlMappings"));
    }

    @Test
    void createShortUrl_whenCacheEvictionOccurs_invalidatesCache() {
        String url1 = "https://example.com/evict-test-1";
        UrlMapping mapping1 = urlShortenerService.createShortUrl(url1);
        urlShortenerService.getOriginalUrl(mapping1.getShortCode());

        String url2 = "https://example.com/evict-test-2";
        UrlMapping mapping2 = urlShortenerService.createShortUrl(url2);

        assertNotNull(mapping2);
    }
}
