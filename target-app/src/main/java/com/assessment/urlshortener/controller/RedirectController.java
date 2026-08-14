package com.assessment.urlshortener.controller;

import com.assessment.urlshortener.entity.ShortUrl;
import com.assessment.urlshortener.service.UrlShortenerService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Not under {@code /api} — the redirect is a top-level path
 * ({@code GET /{code}}), unlike the rest of the API surface.
 */
@RestController
@Validated
@Slf4j
@Tag(name = "Redirect")
public class RedirectController {

    private final UrlShortenerService service;

    public RedirectController(UrlShortenerService service) {
        this.service = service;
    }

    @GetMapping("/{code}")
    @Operation(summary = "Redirect to the original URL and record a click")
    @ApiResponses({
            @ApiResponse(responseCode = "302", description = "Redirected"),
            @ApiResponse(responseCode = "404", description = "Code not found")
    })
    public ResponseEntity<Void> redirect(@PathVariable String code) {
        ShortUrl shortUrl = service.resolveAndRecordClick(code);
        return ResponseEntity.status(HttpStatus.FOUND)
                .location(URI.create(shortUrl.getOriginalUrl()))
                .build();
    }
}
