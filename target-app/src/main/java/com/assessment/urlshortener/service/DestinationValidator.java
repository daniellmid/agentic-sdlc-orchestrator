package com.assessment.urlshortener.service;

import com.assessment.urlshortener.constants.ServiceConstants;
import com.assessment.urlshortener.exception.ApplicationException;
import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Locale;

/**
 * SSRF prevention: a URL shortener is an SSRF delivery mechanism by
 * construction. Scheme allowlisting (see {@code ShortenRequest}) does not
 * stop it — loopback and private-network URLs are valid {@code http://}.
 * Validation runs against the RESOLVED IP, not the hostname string, or DNS
 * rebinding walks straight through a hostname-only check.
 */
@Component
public class DestinationValidator {

    public void validate(String url) {
        URI uri = parse(url);
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            throw new ApplicationException(400, "BAD_REQUEST", ServiceConstants.INVALID_URL_MESSAGE, null);
        }
        if (host.toLowerCase(Locale.ROOT).endsWith(".internal")) {
            throw new ApplicationException(400, "BAD_REQUEST", ServiceConstants.DESTINATION_NOT_ALLOWED_MESSAGE, null);
        }

        InetAddress[] resolved;
        try {
            resolved = InetAddress.getAllByName(host);
        } catch (UnknownHostException e) {
            throw new ApplicationException(400, "BAD_REQUEST", ServiceConstants.INVALID_URL_MESSAGE, null);
        }
        for (InetAddress address : resolved) {
            if (isPrivateAddress(address)) {
                throw new ApplicationException(
                        400, "BAD_REQUEST", ServiceConstants.DESTINATION_NOT_ALLOWED_MESSAGE, null);
            }
        }
    }

    private boolean isPrivateAddress(InetAddress address) {
        return address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isAnyLocalAddress()
                || address.isMulticastAddress();
    }

    private URI parse(String url) {
        try {
            return new URI(url);
        } catch (URISyntaxException e) {
            throw new ApplicationException(400, "BAD_REQUEST", ServiceConstants.INVALID_URL_MESSAGE, null);
        }
    }
}
