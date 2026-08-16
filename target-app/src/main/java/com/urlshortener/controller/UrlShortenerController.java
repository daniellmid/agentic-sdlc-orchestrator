package com.urlshortener.controller;

import com.urlshortener.service.UrlShortenerService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
public class UrlShortenerController {

    private final UrlShortenerService urlShortenerService;

    public UrlShortenerController(UrlShortenerService urlShortenerService) {
        this.urlShortenerService = urlShortenerService;
    }

    @PostMapping("/api/shorten")
    public ResponseEntity<ShortenResponse> shortenUrl(
            @Valid @RequestBody ShortenRequest request) {
        String shortUrl = urlShortenerService.shortenUrl(request.longUrl());
        return ResponseEntity.status(HttpStatus.CREATED)
            .body(new ShortenResponse(shortUrl));
    }

    @GetMapping("/{code}")
    public ResponseEntity<Void> redirect(
            @PathVariable @Pattern(regexp = "[a-zA-Z0-9]{6}") String code,
            HttpServletRequest request) {
        String longUrl = urlShortenerService.resolveCode(code);
        
        String ipAddress = extractIpAddress(request);
        String userAgent = request.getHeader("User-Agent");
        urlShortenerService.recordClick(code, ipAddress, userAgent);

        return ResponseEntity.status(HttpStatus.FOUND)
            .location(URI.create(longUrl))
            .build();
    }

    @GetMapping("/api/stats/{code}")
    public ResponseEntity<UrlShortenerService.ClickStats> getStats(
            @PathVariable @Pattern(regexp = "[a-zA-Z0-9]{6}") String code) {
        UrlShortenerService.ClickStats stats = urlShortenerService.getStats(code);
        return ResponseEntity.ok(stats);
    }

    private String extractIpAddress(HttpServletRequest request) {
        String xForwardedFor = request.getHeader("X-Forwarded-For");
        if (xForwardedFor != null && !xForwardedFor.isEmpty()) {
            return xForwardedFor.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    public record ShortenRequest(
        @NotBlank(message = "Long URL is required")
        @Pattern(regexp = "^https?://.+", message = "Must be valid HTTP/HTTPS URL")
        String longUrl
    ) {}

    public record ShortenResponse(String shortUrl) {}
}
