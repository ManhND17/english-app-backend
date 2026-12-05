package com.example.english_app.service.subscription.appstore;

import com.example.english_app.config.AppStoreProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.crypto.ECDSAVerifier;
import com.nimbusds.jose.util.Base64;
import com.nimbusds.jose.util.X509CertUtils;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.GeneralSecurityException;
import java.security.cert.CertPathValidator;
import java.security.cert.CertificateFactory;
import java.security.cert.PKIXParameters;
import java.security.cert.TrustAnchor;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPublicKey;
import java.text.ParseException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.stream.Collectors;

import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

/**
 * Verifies the JWS Apple signs App Store data with (transactions, renewal info, server notifications): the x5c chain
 * must lead to a configured Apple root and carry Apple's marker extensions, and the leaf key must verify the ES256
 * signature. Mirrors SignedDataVerifier of Apple's app-store-server-library without online revocation checks.
 */
@Component
@Slf4j
public class AppStoreJwsVerifier {

    /** Marker extension of the App Store receipt-signing leaf certificate. */
    private static final String LEAF_OID = "1.2.840.113635.100.6.11.1";
    /** Marker extension of the Apple Worldwide Developer Relations intermediate certificate. */
    private static final String INTERMEDIATE_OID = "1.2.840.113635.100.6.2.1";
    private static final int CHAIN_LENGTH = 3;

    private final List<X509Certificate> roots;
    private final ObjectMapper objectMapper;

    public AppStoreJwsVerifier(AppStoreProperties properties, ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
        this.roots = properties.isEnabled() ? loadRoots(properties) : List.of();
        if (properties.isEnabled() && roots.isEmpty()) {
            throw new IllegalStateException(
                    "app-store.enabled needs app-store.root-certificates or root-certificate-paths");
        }
    }

    /** Returns the verified payload; throws IAP_INVALID_PURCHASE when the signature or the chain is not Apple's. */
    public JsonNode verify(String jws) {
        try {
            JWSObject object = JWSObject.parse(jws);
            if (!JWSAlgorithm.ES256.equals(object.getHeader().getAlgorithm())) {
                throw invalid("unexpected algorithm");
            }
            JsonNode payload = objectMapper.readTree(object.getPayload().toString());
            X509Certificate leaf = validateChain(object.getHeader().getX509CertChain(), signedAt(payload));
            if (!object.verify(new ECDSAVerifier((ECPublicKey) leaf.getPublicKey()))) {
                throw invalid("bad signature");
            }
            return payload;
        } catch (ParseException | JsonProcessingException | JOSEException | ClassCastException e) {
            throw invalid(e.getClass().getSimpleName());
        }
    }

    private X509Certificate validateChain(List<Base64> chain, Instant signedAt) {
        if (chain == null || chain.size() != CHAIN_LENGTH) {
            throw invalid("x5c must hold leaf, intermediate and root");
        }
        List<X509Certificate> certificates = chain.stream().map(part -> X509CertUtils.parse(part.decode())).toList();
        if (certificates.contains(null)) {
            throw invalid("unreadable certificate");
        }
        X509Certificate leaf = certificates.get(0);
        X509Certificate intermediate = certificates.get(1);
        if (!roots.contains(certificates.get(2))) {
            throw invalid("chain does not end in a trusted Apple root");
        }
        if (leaf.getExtensionValue(LEAF_OID) == null || intermediate.getExtensionValue(INTERMEDIATE_OID) == null) {
            throw invalid("missing Apple certificate markers");
        }
        try {
            PKIXParameters parameters = new PKIXParameters(
                    roots.stream().map(root -> new TrustAnchor(root, null)).collect(Collectors.toSet()));
            // Without OCSP the chain is checked at the signing time, as Apple's own verifier does offline.
            parameters.setRevocationEnabled(false);
            parameters.setDate(Date.from(signedAt));
            CertPathValidator.getInstance("PKIX").validate(
                    CertificateFactory.getInstance("X.509").generateCertPath(List.of(leaf, intermediate)), parameters);
        } catch (GeneralSecurityException e) {
            throw invalid("chain validation failed: " + e.getMessage());
        }
        return leaf;
    }

    private static Instant signedAt(JsonNode payload) {
        JsonNode signedDate = payload.get("signedDate");
        return signedDate != null && signedDate.canConvertToLong()
                ? Instant.ofEpochMilli(signedDate.asLong())
                : Instant.now();
    }

    private static List<X509Certificate> loadRoots(AppStoreProperties properties) {
        List<String> sources = new ArrayList<>(properties.getRootCertificates());
        for (String path : properties.getRootCertificatePaths()) {
            try {
                sources.add(Files.readString(Path.of(path), StandardCharsets.ISO_8859_1));
            } catch (IOException e) {
                throw new IllegalStateException("Cannot read App Store root certificate " + path, e);
            }
        }
        return sources.stream()
                .filter(source -> source != null && !source.isBlank())
                .map(AppStoreJwsVerifier::parseCertificate)
                .toList();
    }

    /** Accepts PEM text, base64 DER or raw DER (a .cer file read as ISO-8859-1). */
    private static X509Certificate parseCertificate(String source) {
        X509Certificate certificate = X509CertUtils.parse(source.trim());
        if (certificate == null) {
            certificate = X509CertUtils.parse(decodeBase64(source));
        }
        if (certificate == null) {
            certificate = X509CertUtils.parse(source.getBytes(StandardCharsets.ISO_8859_1));
        }
        if (certificate == null) {
            throw new IllegalStateException("Invalid App Store root certificate");
        }
        return certificate;
    }

    private static byte[] decodeBase64(String source) {
        try {
            return java.util.Base64.getMimeDecoder().decode(source.trim());
        } catch (IllegalArgumentException e) {
            return new byte[0];
        }
    }

    private static AppException invalid(String reason) {
        log.warn("App Store signed data rejected: {}", reason);
        return new AppException(ErrorCode.IAP_INVALID_PURCHASE);
    }
}
