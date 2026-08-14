package com.assessment.urlshortener.controller;

import com.assessment.urlshortener.entity.ShortUrl;
import com.assessment.urlshortener.model.ShortenRequest;
import com.assessment.urlshortener.model.ShortenResponse;
import com.assessment.urlshortener.model.StatsResponse;
import com.assessment.urlshortener.service.UrlShortenerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/** Create and inspect short URLs. No business logic here — see {@link UrlShortenerService}. */
@RestController
@RequestMapping("/api")
@Validated
@Slf4j
@Tag(name = "URL Shortener")
public class ShortenController {

    private final UrlShortenerService service;

    public ShortenController(UrlShortenerService service) {
        this.service = service;
    }

    @PostMapping("/shorten")
    @Operation(summary = "Shorten a URL")
    @ApiResponses({
            @ApiResponse(responseCode = "201", description = "Short URL created"),
            @ApiResponse(responseCode = "400", description = "Invalid or disallowed URL")
    })
    public ResponseEntity<ShortenResponse> shorten(@Valid @RequestBody ShortenRequest request) {
        ShortUrl shortUrl = service.shorten(request.url());
        String location = ServletUriComponentsBuilder.fromCurrentContextPath()
                .path("/{code}")
                .buildAndExpand(shortUrl.getCode())
                .toUriString();
        return ResponseEntity.status(HttpStatus.CREATED).body(new ShortenResponse(shortUrl.getCode(), location));
    }

    @GetMapping("/{code}/stats")
    @Operation(summary = "Get click statistics for a short code")
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "Stats returned"),
            @ApiResponse(responseCode = "404", description = "Code not found")
    })
    public ResponseEntity<StatsResponse> stats(@PathVariable String code) {
        ShortUrl shortUrl = service.getStats(code);
        StatsResponse response = new StatsResponse(
                shortUrl.getCode(), shortUrl.getOriginalUrl(), shortUrl.getClicks(), shortUrl.getCreatedAt());
        return ResponseEntity.ok(response);
    }
}
