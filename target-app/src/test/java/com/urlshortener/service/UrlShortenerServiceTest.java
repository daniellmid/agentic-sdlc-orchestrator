package com.urlshortener.service;

import com.urlshortener.dto.ShortenRequest;
import com.urlshortener.dto.ShortenResponse;
import com.urlshortener.dto.StatsResponse;
import com.urlshortener.entity.UrlMapping;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.UrlMappingRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UrlShortenerServiceTest {

    @Mock
    private UrlMappingRepository repository;

    @InjectMocks
    private UrlShortenerService service;

    @Test
    void shortenUrl_validUrl_returnsResponseWithShortCode() {
        ShortenRequest request = new ShortenRequest("https://example.com/page");
        when(repository.findByShortCode(anyString())).thenReturn(Optional.empty());
        when(repository.save(any(UrlMapping.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShortenResponse response = service.shortenUrl(request);

        assertThat(response.shortCode()).hasSize(7);
        assertThat(response.shortUrl()).startsWith("http://localhost:8080/");
        verify(repository).save(any(UrlMapping.class));
    }

    @Test
    void shortenUrl_invalidUrlFormat_throwsApplicationException() {
        ShortenRequest request = new ShortenRequest("not-a-url");

        assertThatThrownBy(() -> service.shortenUrl(request))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Invalid URL format")
            .hasFieldOrPropertyWithValue("statusCode", 400);

        verify(repository, never()).save(any());
    }

    @Test
    void shortenUrl_collisionOccurs_retriesAndSucceeds() {
        ShortenRequest request = new ShortenRequest("https://example.com");
        when(repository.findByShortCode(anyString()))
            .thenReturn(Optional.of(new UrlMapping()))
            .thenReturn(Optional.empty());
        when(repository.save(any(UrlMapping.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShortenResponse response = service.shortenUrl(request);

        assertThat(response.shortCode()).isNotNull();
        verify(repository, times(2)).findByShortCode(anyString());
    }

    @Test
    void shortenUrl_maxCollisions_throwsApplicationException() {
        ShortenRequest request = new ShortenRequest("https://example.com");
        when(repository.findByShortCode(anyString())).thenReturn(Optional.of(new UrlMapping()));

        assertThatThrownBy(() -> service.shortenUrl(request))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Failed to generate unique short code")
            .hasFieldOrPropertyWithValue("statusCode", 500);
    }

    @Test
    void getOriginalUrl_existingShortCode_incrementsAccessCountAndReturnsUrl() {
        String shortCode = "abc123";
        UrlMapping mapping = new UrlMapping();
        mapping.setShortCode(shortCode);
        mapping.setOriginalUrl("https://example.com");
        mapping.setAccessCount(5L);
        when(repository.findByShortCode(shortCode)).thenReturn(Optional.of(mapping));
        ArgumentCaptor<UrlMapping> captor = ArgumentCaptor.forClass(UrlMapping.class);

        String result = service.getOriginalUrl(shortCode);

        assertThat(result).isEqualTo("https://example.com");
        verify(repository).save(captor.capture());
        assertThat(captor.getValue().getAccessCount()).isEqualTo(6L);
        assertThat(captor.getValue().getLastAccessedAt()).isNotNull();
    }

    @Test
    void getOriginalUrl_nonExistentShortCode_throwsApplicationException() {
        when(repository.findByShortCode("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getOriginalUrl("missing"))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Short code not found")
            .hasFieldOrPropertyWithValue("statusCode", 404);
    }

    @Test
    void getStats_existingShortCode_returnsStatsResponse() {
        String shortCode = "xyz789";
        Instant createdAt = Instant.parse("2024-01-01T00:00:00Z");
        Instant lastAccessedAt = Instant.parse("2024-01-02T00:00:00Z");
        UrlMapping mapping = new UrlMapping();
        mapping.setShortCode(shortCode);
        mapping.setOriginalUrl("https://test.com");
        mapping.setAccessCount(42L);
        mapping.setCreatedAt(createdAt);
        mapping.setLastAccessedAt(lastAccessedAt);
        when(repository.findByShortCode(shortCode)).thenReturn(Optional.of(mapping));

        StatsResponse stats = service.getStats(shortCode);

        assertThat(stats.shortCode()).isEqualTo(shortCode);
        assertThat(stats.originalUrl()).isEqualTo("https://test.com");
        assertThat(stats.accessCount()).isEqualTo(42L);
        assertThat(stats.createdAt()).isEqualTo(createdAt);
        assertThat(stats.lastAccessedAt()).isEqualTo(lastAccessedAt);
    }

    @Test
    void getStats_nonExistentShortCode_throwsApplicationException() {
        when(repository.findByShortCode("missing")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStats("missing"))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Short code not found")
            .hasFieldOrPropertyWithValue("statusCode", 404);
    }
}