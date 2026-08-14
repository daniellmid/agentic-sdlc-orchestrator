package com.assessment.urlshortener.service;

import com.assessment.urlshortener.constants.ServiceConstants;
import org.springframework.stereotype.Component;

import java.math.BigInteger;
import java.security.SecureRandom;

/**
 * Short codes must not be enumerable — a sequential counter encoded to
 * Base62 lets an attacker walk every link in the system. Codes come from
 * {@link SecureRandom}; collision handling (retry against the repository)
 * lives in the service, which is the layer with database access.
 */
@Component
public class ShortCodeGenerator {

    private static final SecureRandom RANDOM = new SecureRandom();

    public String generate() {
        byte[] bytes = new byte[ServiceConstants.SHORT_CODE_BYTE_LENGTH];
        RANDOM.nextBytes(bytes);
        return encodeBase62(bytes);
    }

    private String encodeBase62(byte[] bytes) {
        BigInteger value = new BigInteger(1, bytes);
        BigInteger base = BigInteger.valueOf(ServiceConstants.BASE62_ALPHABET.length());
        StringBuilder encoded = new StringBuilder();

        while (value.compareTo(BigInteger.ZERO) > 0) {
            BigInteger[] divRem = value.divideAndRemainder(base);
            encoded.append(ServiceConstants.BASE62_ALPHABET.charAt(divRem[1].intValue()));
            value = divRem[0];
        }
        encoded.reverse();

        if (encoded.length() > ServiceConstants.SHORT_CODE_LENGTH) {
            return encoded.substring(encoded.length() - ServiceConstants.SHORT_CODE_LENGTH);
        }
        while (encoded.length() < ServiceConstants.SHORT_CODE_LENGTH) {
            encoded.insert(0, ServiceConstants.BASE62_ALPHABET.charAt(0));
        }
        return encoded.toString();
    }
}
