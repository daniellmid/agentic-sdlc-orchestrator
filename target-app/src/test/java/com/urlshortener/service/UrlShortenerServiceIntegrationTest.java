package com.urlshortener.service;

import com.urlshortener.dto.ShortenRequest;
import com.urlshortener.dto.ShortenResponse;
import com.urlshortener.dto.StatsResponse;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.UrlMappingRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DataJpaTest
@Import(UrlShortenerService.class)
@ActiveProfiles("test")
class UrlShortenerServiceIntegrationTest {

    @Autowired
    private UrlMappingRepository repository;

    @Autowired
    private UrlShortenerService service;

    @BeforeEach
    void setUp() {
        repository.deleteAll();
    }

    @Test
    void shortenUrl_validUrl_persistsAndRetrievesCorrectly() {
        ShortenRequest request = new ShortenRequest("https://example.com/test");

        ShortenResponse response = service.shortenUrl(request);
        String originalUrl = service.getOriginalUrl(response.shortCode());

        assertThat(originalUrl).isEqualTo("https://example.com/test");
        assertThat(repository.findByShortCode(response.shortCode())).isPresent();
    }

    @Test
    void getOriginalUrl_multipleAccesses_incrementsAccessCountCorrectly() {
        ShortenRequest request = new ShortenRequest("https://example.com");
        ShortenResponse response = service.shortenUrl(request);

        service.getOriginalUrl(response.shortCode());
        service.getOriginalUrl(response.shortCode());
        service.getOriginalUrl(response.shortCode());
        StatsResponse stats = service.getStats(response.shortCode());

        assertThat(stats.accessCount()).isEqualTo(3L);
        assertThat(stats.lastAccessedAt()).isNotNull();
    }

    @Test
    void shortenUrl_duplicateUrls_generatesUniqueShortCodes() {
        ShortenRequest request = new ShortenRequest("https://example.com");

        ShortenResponse response1 = service.shortenUrl(request);
        ShortenResponse response2 = service.shortenUrl(request);

        assertThat(response1.shortCode()).isNotEqualTo(response2.shortCode());
        assertThat(repository.count()).isEqualTo(2);
    }

    @Test
    void getStats_afterShorteningAndAccessing_returnsAccurateStats() {
        ShortenRequest request = new ShortenRequest("https://test.com/page");
        ShortenResponse response = service.shortenUrl(request);
        service.getOriginalUrl(response.shortCode());

        StatsResponse stats = service.getStats(response.shortCode());

        assertThat(stats.shortCode()).isEqualTo(response.shortCode());
        assertThat(stats.originalUrl()).isEqualTo("https://test.com/page");
        assertThat(stats.accessCount()).isEqualTo(1L);
        assertThat(stats.createdAt()).isNotNull();
        assertThat(stats.lastAccessedAt()).isNotNull();
        assertThat(stats.lastAccessedAt()).isAfter(stats.createdAt());
    }

    @Test
    void getOriginalUrl_deletedShortCode_throwsApplicationException() {
        ShortenRequest request = new ShortenRequest("https://example.com");
        ShortenResponse response = service.shortenUrl(request);
        repository.deleteAll();

        assertThatThrownBy(() -> service.getOriginalUrl(response.shortCode()))
            .isInstanceOf(ApplicationException.class)
            .hasMessageContaining("Short code not found");
    }

    @Test
    void shortenUrl_variousValidUrlFormats_persistsAllCorrectly() {
        ShortenResponse resp1 = service.shortenUrl(new ShortenRequest("http://example.com"));
        ShortenResponse resp2 = service.shortenUrl(new ShortenRequest("https://sub.example.co.uk/path"));
        ShortenResponse resp3 = service.shortenUrl(new ShortenRequest("https://example.io/path?query=1"));

        assertThat(service.getOriginalUrl(resp1.shortCode())).isEqualTo("http://example.com");
        assertThat(service.getOriginalUrl(resp2.shortCode())).isEqualTo("https://sub.example.co.uk/path");
        assertThat(service.getOriginalUrl(resp3.shortCode())).isEqualTo("https://example.io/path?query=1");
        assertThat(repository.count()).isEqualTo(3);
    }
}