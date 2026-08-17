package com.urlshortener.service;

import com.urlshortener.entity.ShortenedUrl;
import com.urlshortener.exception.InvalidUrlException;
import com.urlshortener.exception.UrlNotFoundException;
import com.urlshortener.model.ShortUrlResponse;
import com.urlshortener.repository.UrlRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UrlServiceTest {

    @Mock
    private UrlRepository urlRepository;

    @Mock
    private ShortCodeGenerator shortCodeGenerator;

    @InjectMocks
    private UrlService urlService;

    @Test
    void shortenUrl_whenValidHttpsUrl_returnsShortenedResponse() throws Exception {
        String longUrl = "https://example.com/path";
        String shortCode = "abc123";
        when(shortCodeGenerator.generateUniqueShortCode()).thenReturn(shortCode);
        when(urlRepository.save(any(ShortenedUrl.class))).thenAnswer(i -> i.getArgument(0));

        ShortUrlResponse response = urlService.shortenUrl(longUrl);

        assertEquals(shortCode, response.getShortCode());
        assertEquals(longUrl, response.getOriginalUrl());
        ArgumentCaptor<ShortenedUrl> captor = ArgumentCaptor.forClass(ShortenedUrl.class);
        verify(urlRepository).save(captor.capture());
        assertEquals(shortCode, captor.getValue().getShortCode());
        assertEquals(longUrl, captor.getValue().getOriginalUrl());
        assertNotNull(captor.getValue().getCreatedAt());
    }

    @Test
    void shortenUrl_whenUrlIsNull_throwsInvalidUrlException() {
        InvalidUrlException exception = assertThrows(InvalidUrlException.class,
            () -> urlService.shortenUrl(null));
        assertEquals("URL cannot be empty", exception.getMessage());
        verify(urlRepository, never()).save(any());
    }

    @Test
    void shortenUrl_whenUrlIsBlank_throwsInvalidUrlException() {
        InvalidUrlException exception = assertThrows(InvalidUrlException.class,
            () -> urlService.shortenUrl("   "));
        assertEquals("URL cannot be empty", exception.getMessage());
    }

    @Test
    void shortenUrl_whenUrlExceedsMaxLength_throwsInvalidUrlException() {
        String longUrl = "https://example.com/" + "a".repeat(2050);
        InvalidUrlException exception = assertThrows(InvalidUrlException.class,
            () -> urlService.shortenUrl(longUrl));
        assertTrue(exception.getMessage().contains("exceeds maximum length"));
    }

    @Test
    void shortenUrl_whenUrlMissingProtocol_throwsInvalidUrlException() {
        InvalidUrlException exception = assertThrows(InvalidUrlException.class,
            () -> urlService.shortenUrl("example.com"));
        assertEquals("URL must start with http:// or https://", exception.getMessage());
    }

    @Test
    void shortenUrl_whenUrlHasInvalidFormat_throwsInvalidUrlException() {
        InvalidUrlException exception = assertThrows(InvalidUrlException.class,
            () -> urlService.shortenUrl("http://"));
        assertEquals("Invalid URL format", exception.getMessage());
    }

    @Test
    void shortenUrl_whenValidHttpUrl_returnsShortenedResponse() throws Exception {
        String longUrl = "http://example.com";
        String shortCode = "xyz789";
        when(shortCodeGenerator.generateUniqueShortCode()).thenReturn(shortCode);
        when(urlRepository.save(any(ShortenedUrl.class))).thenAnswer(i -> i.getArgument(0));

        ShortUrlResponse response = urlService.shortenUrl(longUrl);

        assertEquals(shortCode, response.getShortCode());
        assertEquals(longUrl, response.getOriginalUrl());
    }

    @Test
    void getOriginalUrl_whenShortCodeExists_returnsOriginalUrl() throws Exception {
        String shortCode = "abc123";
        String originalUrl = "https://example.com";
        ShortenedUrl entity = new ShortenedUrl();
        entity.setShortCode(shortCode);
        entity.setOriginalUrl(originalUrl);
        when(urlRepository.findByShortCode(shortCode)).thenReturn(Optional.of(entity));

        String result = urlService.getOriginalUrl(shortCode);

        assertEquals(originalUrl, result);
        verify(urlRepository).findByShortCode(shortCode);
    }

    @Test
    void getOriginalUrl_whenShortCodeNotFound_throwsUrlNotFoundException() {
        String shortCode = "nonexistent";
        when(urlRepository.findByShortCode(shortCode)).thenReturn(Optional.empty());

        UrlNotFoundException exception = assertThrows(UrlNotFoundException.class,
            () -> urlService.getOriginalUrl(shortCode));
        assertTrue(exception.getMessage().contains("Short code not found"));
        assertTrue(exception.getMessage().contains(shortCode));
    }
}
