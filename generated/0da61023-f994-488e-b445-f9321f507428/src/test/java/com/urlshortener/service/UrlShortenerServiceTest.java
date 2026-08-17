package com.urlshortener.service;

import com.urlshortener.entity.UrlMapping;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.UrlMappingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UrlShortenerServiceTest {

    @Mock
    private UrlMappingRepository urlMappingRepository;

    @InjectMocks
    private UrlShortenerService urlShortenerService;

    @Test
    void getOriginalUrl_whenShortCodeExists_returnsOriginalUrl() {
        String shortCode = "abc12345";
        String originalUrl = "https://example.com";
        UrlMapping mapping = createUrlMapping(shortCode, originalUrl);

        when(urlMappingRepository.findByShortCode(shortCode)).thenReturn(Optional.of(mapping));

        String result = urlShortenerService.getOriginalUrl(shortCode);

        assertEquals(originalUrl, result);
        verify(urlMappingRepository).incrementAccessCount(shortCode);
    }

    @Test
    void getOriginalUrl_whenShortCodeNotFound_throwsApplicationException() {
        String shortCode = "notfound";
        when(urlMappingRepository.findByShortCode(shortCode)).thenReturn(Optional.empty());

        ApplicationException exception = assertThrows(ApplicationException.class,
                () -> urlShortenerService.getOriginalUrl(shortCode));

        assertTrue(exception.getMessage().contains("Short code not found"));
        verify(urlMappingRepository, never()).incrementAccessCount(anyString());
    }

    @Test
    void createShortUrl_whenUrlIsValid_createsAndReturnsMapping() {
        String originalUrl = "https://example.com/long-url";
        UrlMapping savedMapping = createUrlMapping("abc12345", originalUrl);

        when(urlMappingRepository.findByShortCode(anyString())).thenReturn(Optional.empty());
        when(urlMappingRepository.save(any(UrlMapping.class))).thenReturn(savedMapping);

        UrlMapping result = urlShortenerService.createShortUrl(originalUrl);

        assertNotNull(result);
        assertEquals(originalUrl, result.getOriginalUrl());
        assertNotNull(result.getShortCode());
        verify(urlMappingRepository).save(any(UrlMapping.class));
    }

    @Test
    void createShortUrl_whenUrlIsNull_throwsApplicationException() {
        ApplicationException exception = assertThrows(ApplicationException.class,
                () -> urlShortenerService.createShortUrl(null));

        assertTrue(exception.getMessage().contains("cannot be empty"));
        verify(urlMappingRepository, never()).save(any(UrlMapping.class));
    }

    @Test
    void createShortUrl_whenUrlIsEmpty_throwsApplicationException() {
        ApplicationException exception = assertThrows(ApplicationException.class,
                () -> urlShortenerService.createShortUrl("  "));

        assertTrue(exception.getMessage().contains("cannot be empty"));
        verify(urlMappingRepository, never()).save(any(UrlMapping.class));
    }

    @Test
    void createShortUrl_whenShortCodeCollisionOccurs_throwsApplicationException() {
        String originalUrl = "https://example.com";
        UrlMapping existingMapping = createUrlMapping("collision", "https://other.com");

        when(urlMappingRepository.findByShortCode(anyString())).thenReturn(Optional.of(existingMapping));

        ApplicationException exception = assertThrows(ApplicationException.class,
                () -> urlShortenerService.createShortUrl(originalUrl));

        assertTrue(exception.getMessage().contains("collision"));
        verify(urlMappingRepository, never()).save(any(UrlMapping.class));
    }

    private UrlMapping createUrlMapping(String shortCode, String originalUrl) {
        UrlMapping mapping = new UrlMapping();
        mapping.setShortCode(shortCode);
        mapping.setOriginalUrl(originalUrl);
        mapping.setCreatedAt(LocalDateTime.now());
        mapping.setAccessCount(0L);
        return mapping;
    }
}
