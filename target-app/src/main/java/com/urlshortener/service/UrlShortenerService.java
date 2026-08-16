package com.urlshortener.service;

import com.urlshortener.entity.ClickEvent;
import com.urlshortener.entity.ShortenedUrl;
import com.urlshortener.exception.ApplicationException;
import com.urlshortener.repository.ClickEventRepository;
import com.urlshortener.repository.ShortenedUrlRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.retry.annotation.Backoff;
import org.springframework.retry.annotation.Retryable;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class UrlShortenerService {

    private final ShortenedUrlRepository shortenedUrlRepository;
    private final ClickEventRepository clickEventRepository;
    private final CodeGeneratorService codeGeneratorService;
    private final String baseUrl;

    public UrlShortenerService(
            ShortenedUrlRepository shortenedUrlRepository,
            ClickEventRepository clickEventRepository,
            CodeGeneratorService codeGeneratorService,
            @Value("${app.shortener.baseUrl}") String baseUrl) {
        this.shortenedUrlRepository = shortenedUrlRepository;
        this.clickEventRepository = clickEventRepository;
        this.codeGeneratorService = codeGeneratorService;
        this.baseUrl = baseUrl;
    }

    @Transactional
    @Retryable(
        retryFor = {ApplicationException.class},
        maxAttempts = 3,
        backoff = @Backoff(delay = 100)
    )
    public String shortenUrl(String longUrl) {
        Optional<ShortenedUrl> existing = shortenedUrlRepository.findByLongUrl(longUrl);
        if (existing.isPresent()) {
            return buildShortUrl(existing.get().getShortCode());
        }

        String code = codeGeneratorService.generate();
        if (shortenedUrlRepository.existsByShortCode(code)) {
            throw new ApplicationException("Code collision occurred, retrying");
        }

        ShortenedUrl shortened = new ShortenedUrl();
        shortened.setShortCode(code);
        shortened.setLongUrl(longUrl);
        shortened.setCreatedAt(LocalDateTime.now());
        shortenedUrlRepository.save(shortened);

        return buildShortUrl(code);
    }

    @Transactional(readOnly = true)
    public String resolveCode(String code) {
        ShortenedUrl url = shortenedUrlRepository.findByShortCode(code)
            .orElseThrow(() -> new ApplicationException("Short code not found: " + code));
        return url.getLongUrl();
    }

    @Async("clickTrackingExecutor")
    public void recordClick(String code, String ipAddress, String userAgent) {
        ClickEvent event = new ClickEvent();
        event.setShortCode(code);
        event.setClickedAt(LocalDateTime.now());
        event.setIpAddress(ipAddress);
        event.setUserAgent(userAgent);
        clickEventRepository.save(event);
    }

    @Transactional(readOnly = true)
    public ClickStats getStats(String code) {
        if (!shortenedUrlRepository.existsByShortCode(code)) {
            throw new ApplicationException("Short code not found: " + code);
        }

        List<ClickEvent> events = clickEventRepository.findByShortCodeOrderByClickedAtAsc(code);
        long count = events.size();
        LocalDateTime firstClick = events.isEmpty() ? null : events.get(0).getClickedAt();
        LocalDateTime lastClick = events.isEmpty() ? null : events.get(events.size() - 1).getClickedAt();

        return new ClickStats(code, count, firstClick, lastClick);
    }

    private String buildShortUrl(String code) {
        return baseUrl + "/" + code;
    }

    public record ClickStats(String code, long clickCount, LocalDateTime firstClick, LocalDateTime lastClick) {}
}
