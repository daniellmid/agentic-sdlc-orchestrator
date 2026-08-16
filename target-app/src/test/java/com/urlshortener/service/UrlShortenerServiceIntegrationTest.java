package com.urlshortener.service;

import com.urlshortener.entity.ClickEvent;
import com.urlshortener.entity.ShortenedUrl;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.ClickEventRepository;
import com.urlshortener.repository.ShortenedUrlRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@TestPropertySource(properties = {
    "app.shortener.baseUrl=http://short.test",
    "spring.jpa.hibernate.ddl-auto=create-drop"
})
@Transactional
class UrlShortenerServiceIntegrationTest {

    @Autowired
    private UrlShortenerService urlShortenerService;

    @Autowired
    private ShortenedUrlRepository shortenedUrlRepository;

    @Autowired
    private ClickEventRepository clickEventRepository;

    @BeforeEach
    void setUp() {
        clickEventRepository.deleteAll();
        shortenedUrlRepository.deleteAll();
    }

    @Test
    void shortenUrl_newUrl_persistsAndReturnsShortUrl() {
        String longUrl = "https://example.com/very/long/path";

        String shortUrl = urlShortenerService.shortenUrl(longUrl);

        assertThat(shortUrl).startsWith("http://short.test/");
        String code = shortUrl.substring(shortUrl.lastIndexOf('/') + 1);
        assertThat(code).hasSize(6);
        
        ShortenedUrl saved = shortenedUrlRepository.findByShortCode(code).orElseThrow();
        assertThat(saved.getLongUrl()).isEqualTo(longUrl);
        assertThat(saved.getCreatedAt()).isNotNull();
    }

    @Test
    void shortenUrl_duplicateLongUrl_returnsExistingShortUrl() {
        String longUrl = "https://example.com/duplicate";
        String firstShortUrl = urlShortenerService.shortenUrl(longUrl);
        String secondShortUrl = urlShortenerService.shortenUrl(longUrl);

        assertThat(firstShortUrl).isEqualTo(secondShortUrl);
        assertThat(shortenedUrlRepository.findAll()).hasSize(1);
    }

    @Test
    void resolveCode_validCode_returnsOriginalUrl() {
        String longUrl = "https://example.com/resolve-test";
        String shortUrl = urlShortenerService.shortenUrl(longUrl);
        String code = shortUrl.substring(shortUrl.lastIndexOf('/') + 1);

        String resolved = urlShortenerService.resolveCode(code);

        assertThat(resolved).isEqualTo(longUrl);
    }

    @Test
    void resolveCode_invalidCode_throwsException() {
        assertThatThrownBy(() -> urlShortenerService.resolveCode("invalid"))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Short code not found");
    }

    @Test
    void recordClick_validCode_persistsClickEvent() throws InterruptedException {
        String longUrl = "https://example.com/click-test";
        String shortUrl = urlShortenerService.shortenUrl(longUrl);
        String code = shortUrl.substring(shortUrl.lastIndexOf('/') + 1);

        urlShortenerService.recordClick(code, "192.168.1.1", "TestAgent/1.0");
        Thread.sleep(200);

        ClickEvent saved = clickEventRepository.findByShortCodeOrderByClickedAtAsc(code).get(0);
        assertThat(saved.getShortCode()).isEqualTo(code);
        assertThat(saved.getIpAddress()).isEqualTo("192.168.1.1");
        assertThat(saved.getUserAgent()).isEqualTo("TestAgent/1.0");
    }

    @Test
    void getStats_multipleClicks_calculatesCorrectStats() throws InterruptedException {
        String longUrl = "https://example.com/stats-test";
        String shortUrl = urlShortenerService.shortenUrl(longUrl);
        String code = shortUrl.substring(shortUrl.lastIndexOf('/') + 1);

        urlShortenerService.recordClick(code, "192.168.1.1", "Agent1");
        Thread.sleep(50);
        urlShortenerService.recordClick(code, "192.168.1.2", "Agent2");
        Thread.sleep(200);

        UrlShortenerService.ClickStats stats = urlShortenerService.getStats(code);

        assertThat(stats.clickCount()).isEqualTo(2);
        assertThat(stats.firstClick()).isBefore(stats.lastClick());
    }

    @Test
    void getStats_noClicks_returnsEmptyStats() {
        String longUrl = "https://example.com/no-clicks";
        String shortUrl = urlShortenerService.shortenUrl(longUrl);
        String code = shortUrl.substring(shortUrl.lastIndexOf('/') + 1);

        UrlShortenerService.ClickStats stats = urlShortenerService.getStats(code);

        assertThat(stats.clickCount()).isEqualTo(0);
        assertThat(stats.firstClick()).isNull();
        assertThat(stats.lastClick()).isNull();
    }
}