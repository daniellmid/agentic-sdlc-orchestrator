package com.urlshortener.controller;

import com.urlshortener.exception.ApplicationException;
import com.urlshortener.model.ShortUrlRequest;
import com.urlshortener.model.ShortUrlResponse;
import com.urlshortener.model.UrlStats;
import com.urlshortener.service.StatsService;
import com.urlshortener.service.UrlService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.net.URI;

@RestController
public class UrlShortenerController {
    
    private final UrlService urlService;
    private final StatsService statsService;

    public UrlShortenerController(UrlService urlService, StatsService statsService) {
        this.urlService = urlService;
        this.statsService = statsService;
    }

    @PostMapping("/api/shorten")
    public ResponseEntity<ShortUrlResponse> shortenUrl(@Valid @RequestBody ShortUrlRequest request) 
            throws ApplicationException {
        ShortUrlResponse response = urlService.shortenUrl(request.getUrl());
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/{shortCode}")
    public ResponseEntity<Void> redirect(
            @PathVariable String shortCode,
            HttpServletRequest request) throws ApplicationException {
        
        String originalUrl = urlService.getOriginalUrl(shortCode);
        
        String userAgent = request.getHeader("User-Agent");
        String referer = request.getHeader("Referer");
        statsService.recordRedirect(shortCode, userAgent, referer);
        
        return ResponseEntity.status(HttpStatus.FOUND)
            .location(URI.create(originalUrl))
            .build();
    }

    @GetMapping("/api/stats/{shortCode}")
    public ResponseEntity<UrlStats> getStats(@PathVariable String shortCode) 
            throws ApplicationException {
        UrlStats stats = statsService.getStats(shortCode);
        return ResponseEntity.ok(stats);
    }
}