package com.urlshortener.service;

import com.urlshortener.entity.ShortenedUrl;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.UrlNotFoundException;
import com.urlshortener.model.ShortUrlResponse;
import com.urlshortener.repository.UrlRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class UrlServiceIntegrationTest {

    @Autowired
    private UrlService urlService;

    @Autowired
    private UrlRepository urlRepository;

    @AfterEach
    void cleanup() {
        urlRepository.deleteAll();
    }

    @Test
    void shortenUrl_whenValidUrl_persistsToDatabase() throws Exception {
        String longUrl = "https://example.com/test";

        ShortUrlResponse response = urlService.shortenUrl(longUrl);

        assertNotNull(response.getShortCode());
        assertEquals(longUrl, response.getOriginalUrl());
        
        ShortenedUrl persisted = urlRepository.findByShortCode(response.getShortCode())
            .orElseThrow();
        assertEquals(longUrl, persisted.getOriginalUrl());
        assertNotNull(persisted.getCreatedAt());
    }

    @Test
    void getOriginalUrl_afterShortening_retrievesCorrectUrl() throws Exception {
        String longUrl = "https://example.com/integration";
        ShortUrlResponse shortened = urlService.shortenUrl(longUrl);

        String retrieved = urlService.getOriginalUrl(shortened.getShortCode());

        assertEquals(longUrl, retrieved);
    }

    @Test
    void shortenUrl_whenInvalidUrl_doesNotPersist() {
        String invalidUrl = "not-a-url";

        assertThrows(InvalidUrlException.class, () -> urlService.shortenUrl(invalidUrl));

        assertEquals(0, urlRepository.count());
    }

    @Test
    void getOriginalUrl_whenNonexistentShortCode_throwsNotFoundException() {
        assertThrows(UrlNotFoundException.class,
            () -> urlService.getOriginalUrl("nocode"));
    }

    @Test
    void shortenUrl_withMaxLengthUrl_succeeds() throws Exception {
        String longUrl = "https://example.com/" + "a".repeat(2020);

        ShortUrlResponse response = urlService.shortenUrl(longUrl);

        assertNotNull(response.getShortCode());
        String retrieved = urlService.getOriginalUrl(response.getShortCode());
        assertEquals(longUrl, retrieved);
    }
}
