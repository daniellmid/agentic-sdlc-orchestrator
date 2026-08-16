package com.urlshortener.service;

import com.urlshortener.entity.ClickEvent;
import com.urlshortener.entity.ShortenedUrl;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.ClickEventRepository;
import com.urlshortener.repository.ShortenedUrlRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UrlShortenerServiceTest {

    @Mock
    private ShortenedUrlRepository shortenedUrlRepository;

    @Mock
    private ClickEventRepository clickEventRepository;

    @Mock
    private CodeGeneratorService codeGeneratorService;

    @InjectMocks
    private UrlShortenerService urlShortenerService;

    @Test
    void shortenUrl_newUrl_generatesCodeAndSaves() {
        String longUrl = "https://example.com/path";
        String code = "abc123";
        when(shortenedUrlRepository.findByLongUrl(longUrl)).thenReturn(Optional.empty());
        when(codeGeneratorService.generate()).thenReturn(code);
        when(shortenedUrlRepository.existsByShortCode(code)).thenReturn(false);

        String result = urlShortenerService.shortenUrl(longUrl);

        assertThat(result).isEqualTo("null/abc123");
        verify(shortenedUrlRepository).save(any(ShortenedUrl.class));
        verify(codeGeneratorService).generate();
    }

    @Test
    void shortenUrl_existingUrl_returnsExistingCode() {
        String longUrl = "https://example.com/path";
        ShortenedUrl existing = new ShortenedUrl();
        existing.setShortCode("xyz789");
        existing.setLongUrl(longUrl);
        when(shortenedUrlRepository.findByLongUrl(longUrl)).thenReturn(Optional.of(existing));

        String result = urlShortenerService.shortenUrl(longUrl);

        assertThat(result).isEqualTo("null/xyz789");
        verify(shortenedUrlRepository, never()).save(any());
        verify(codeGeneratorService, never()).generate();
    }

    @Test
    void shortenUrl_codeCollision_throwsApplicationException() {
        String longUrl = "https://example.com/path";
        String code = "collision";
        when(shortenedUrlRepository.findByLongUrl(longUrl)).thenReturn(Optional.empty());
        when(codeGeneratorService.generate()).thenReturn(code);
        when(shortenedUrlRepository.existsByShortCode(code)).thenReturn(true);

        assertThatThrownBy(() -> urlShortenerService.shortenUrl(longUrl))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Code collision occurred");

        verify(shortenedUrlRepository, never()).save(any());
    }

    @Test
    void resolveCode_existingCode_returnsLongUrl() {
        String code = "abc123";
        String longUrl = "https://example.com/original";
        ShortenedUrl url = new ShortenedUrl();
        url.setShortCode(code);
        url.setLongUrl(longUrl);
        when(shortenedUrlRepository.findByShortCode(code)).thenReturn(Optional.of(url));

        String result = urlShortenerService.resolveCode(code);

        assertThat(result).isEqualTo(longUrl);
    }

    @Test
    void resolveCode_nonExistentCode_throwsApplicationException() {
        String code = "missing";
        when(shortenedUrlRepository.findByShortCode(code)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> urlShortenerService.resolveCode(code))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Short code not found");
    }

    @Test
    void getStats_existingCode_returnsClickStats() {
        String code = "abc123";
        LocalDateTime first = LocalDateTime.of(2024, 1, 1, 10, 0);
        LocalDateTime last = LocalDateTime.of(2024, 1, 2, 15, 30);
        ClickEvent event1 = new ClickEvent();
        event1.setClickedAt(first);
        ClickEvent event2 = new ClickEvent();
        event2.setClickedAt(last);
        
        when(shortenedUrlRepository.existsByShortCode(code)).thenReturn(true);
        when(clickEventRepository.findByShortCodeOrderByClickedAtAsc(code))
            .thenReturn(Arrays.asList(event1, event2));

        UrlShortenerService.ClickStats stats = urlShortenerService.getStats(code);

        assertThat(stats.code()).isEqualTo(code);
        assertThat(stats.clickCount()).isEqualTo(2);
        assertThat(stats.firstClick()).isEqualTo(first);
        assertThat(stats.lastClick()).isEqualTo(last);
    }

    @Test
    void getStats_noClicks_returnsZeroCountWithNullTimestamps() {
        String code = "abc123";
        when(shortenedUrlRepository.existsByShortCode(code)).thenReturn(true);
        when(clickEventRepository.findByShortCodeOrderByClickedAtAsc(code))
            .thenReturn(Collections.emptyList());

        UrlShortenerService.ClickStats stats = urlShortenerService.getStats(code);

        assertThat(stats.clickCount()).isEqualTo(0);
        assertThat(stats.firstClick()).isNull();
        assertThat(stats.lastClick()).isNull();
    }

    @Test
    void getStats_nonExistentCode_throwsApplicationException() {
        String code = "missing";
        when(shortenedUrlRepository.existsByShortCode(code)).thenReturn(false);

        assertThatThrownBy(() -> urlShortenerService.getStats(code))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Short code not found");
    }

    @Test
    void recordClick_validData_savesClickEvent() {
        String code = "abc123";
        String ip = "192.168.1.1";
        String userAgent = "Mozilla/5.0";

        urlShortenerService.recordClick(code, ip, userAgent);

        verify(clickEventRepository).save(any(ClickEvent.class));
    }
}