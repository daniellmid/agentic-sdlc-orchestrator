package com.urlshortener.service;

import com.urlshortener.exception.ApplicationException;
import com.urlshortener.model.ShortenedUrl;
import com.urlshortener.repository.UrlRepository;
import com.urlshortener.validation.AliasValidator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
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
    private UrlRepository urlRepository;

    @Mock
    private AliasValidator aliasValidator;

    @InjectMocks
    private UrlShortenerService urlShortenerService;

    @Test
    void createShortUrl_whenCustomAliasProvided_savesNormalizedAlias() {
        String originalUrl = "https://example.com";
        String customAlias = "MyAlias";
        String normalizedAlias = "myalias";
        Instant expiresAt = Instant.now().plusSeconds(3600);

        when(aliasValidator.validateAndNormalize(customAlias)).thenReturn(normalizedAlias);
        when(urlRepository.existsByAliasIgnoreCase(normalizedAlias)).thenReturn(false);
        when(urlRepository.save(any(ShortenedUrl.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShortenedUrl result = urlShortenerService.createShortUrl(originalUrl, customAlias, expiresAt);

        assertThat(result.getAlias()).isEqualTo(normalizedAlias);
        assertThat(result.getOriginalUrl()).isEqualTo(originalUrl);
        assertThat(result.getExpiresAt()).isEqualTo(expiresAt);
        verify(aliasValidator).validateAndNormalize(customAlias);
        verify(urlRepository).save(any(ShortenedUrl.class));
    }

    @Test
    void createShortUrl_whenAliasExists_throwsApplicationException() {
        String normalizedAlias = "existingalias";
        when(aliasValidator.validateAndNormalize(anyString())).thenReturn(normalizedAlias);
        when(urlRepository.existsByAliasIgnoreCase(normalizedAlias)).thenReturn(true);

        assertThatThrownBy(() -> urlShortenerService.createShortUrl("https://example.com", "existingAlias", null))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("already exists")
            .hasFieldOrPropertyWithValue("errorCode", "ALIAS_EXISTS")
            .hasFieldOrPropertyWithValue("httpStatus", 409);

        verify(urlRepository, never()).save(any());
    }

    @Test
    void createShortUrl_whenNoCustomAliasProvided_generatesRandomAlias() {
        when(urlRepository.existsByAliasIgnoreCase(anyString())).thenReturn(false);
        when(urlRepository.save(any(ShortenedUrl.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShortenedUrl result = urlShortenerService.createShortUrl("https://example.com", null, null);

        assertThat(result.getAlias()).isNotNull().hasSize(8);
        verify(aliasValidator, never()).validateAndNormalize(anyString());
    }

    @Test
    void createShortUrl_whenRandomAliasCollisionOccurs_retriesGeneration() {
        when(urlRepository.existsByAliasIgnoreCase(anyString()))
            .thenReturn(true)
            .thenReturn(true)
            .thenReturn(false);
        when(urlRepository.save(any(ShortenedUrl.class))).thenAnswer(invocation -> invocation.getArgument(0));

        ShortenedUrl result = urlShortenerService.createShortUrl("https://example.com", "", null);

        assertThat(result.getAlias()).isNotNull();
        verify(urlRepository, times(3)).existsByAliasIgnoreCase(anyString());
    }

    @Test
    void resolveAndRedirect_whenAliasExists_returnsOriginalUrl() {
        String alias = "myalias";
        String originalUrl = "https://example.com";
        ShortenedUrl shortenedUrl = new ShortenedUrl();
        shortenedUrl.setAlias(alias);
        shortenedUrl.setOriginalUrl(originalUrl);
        shortenedUrl.setExpiresAt(null);

        when(aliasValidator.normalize(alias)).thenReturn(alias);
        when(urlRepository.findByAliasIgnoreCase(alias)).thenReturn(Optional.of(shortenedUrl));

        String result = urlShortenerService.resolveAndRedirect(alias);

        assertThat(result).isEqualTo(originalUrl);
    }

    @Test
    void resolveAndRedirect_whenAliasNotFound_throwsApplicationException() {
        String alias = "nonexistent";
        when(aliasValidator.normalize(alias)).thenReturn(alias);
        when(urlRepository.findByAliasIgnoreCase(alias)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlShortenerService.resolveAndRedirect(alias))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("not found")
            .hasFieldOrPropertyWithValue("errorCode", "NOT_FOUND")
            .hasFieldOrPropertyWithValue("httpStatus", 404);
    }

    @Test
    void resolveAndRedirect_whenLinkExpired_throwsApplicationException() {
        String alias = "expiredalias";
        Instant pastTime = Instant.now().minusSeconds(3600);
        ShortenedUrl shortenedUrl = new ShortenedUrl();
        shortenedUrl.setAlias(alias);
        shortenedUrl.setOriginalUrl("https://example.com");
        shortenedUrl.setExpiresAt(pastTime);

        when(aliasValidator.normalize(alias)).thenReturn(alias);
        when(urlRepository.findByAliasIgnoreCase(alias)).thenReturn(Optional.of(shortenedUrl));

        assertThatThrownBy(() -> urlShortenerService.resolveAndRedirect(alias))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("expired")
            .hasFieldOrPropertyWithValue("errorCode", "LINK_EXPIRED")
            .hasFieldOrPropertyWithValue("httpStatus", 410);
    }

    @Test
    void resolveAndRedirect_whenNotExpired_returnsOriginalUrl() {
        String alias = "activealias";
        Instant futureTime = Instant.now().plusSeconds(3600);
        ShortenedUrl shortenedUrl = new ShortenedUrl();
        shortenedUrl.setAlias(alias);
        shortenedUrl.setOriginalUrl("https://example.com");
        shortenedUrl.setExpiresAt(futureTime);

        when(aliasValidator.normalize(alias)).thenReturn(alias);
        when(urlRepository.findByAliasIgnoreCase(alias)).thenReturn(Optional.of(shortenedUrl));

        String result = urlShortenerService.resolveAndRedirect(alias);

        assertThat(result).isEqualTo("https://example.com");
    }
}