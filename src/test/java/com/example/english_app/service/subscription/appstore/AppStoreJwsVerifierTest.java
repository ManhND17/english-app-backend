package com.example.english_app.service.subscription.appstore;

import com.example.english_app.config.AppStoreProperties;
import com.example.english_app.exception.AppException;
import com.example.english_app.exception.ErrorCode;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.nimbusds.jose.JOSEObjectType;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.JWSObject;
import com.nimbusds.jose.Payload;
import com.nimbusds.jose.crypto.ECDSASigner;
import com.nimbusds.jose.util.Base64;
import com.nimbusds.jose.util.Base64URL;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.security.interfaces.ECPrivateKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Fixtures under resources/appstore are a test-only chain carrying Apple's marker extensions; not Apple's keys. */
class AppStoreJwsVerifierTest {

    private static final long SIGNED_AT = System.currentTimeMillis();

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void acceptsPayloadSignedByAChainEndingInTheTrustedRoot() throws Exception {
        String jws = sign(Map.of("productId", "pro_max", "signedDate", SIGNED_AT), chain("leaf", "inter", "root"));

        JsonNode payload = verifier("root").verify(jws);

        assertThat(payload.path("productId").asText()).isEqualTo("pro_max");
    }

    @Test
    void rejectsChainEndingInAnUntrustedRoot() throws Exception {
        String jws = sign(Map.of("signedDate", SIGNED_AT), chain("leaf", "inter", "root"));

        assertInvalid(() -> verifier("other-root").verify(jws));
    }

    @Test
    void rejectsTamperedPayload() throws Exception {
        String[] parts = sign(Map.of("productId", "premium", "signedDate", SIGNED_AT), chain("leaf", "inter", "root"))
                .split("\\.");
        String forged = encodePayload(Map.of("productId", "pro_max", "signedDate", SIGNED_AT));

        assertInvalid(() -> verifier("root").verify(parts[0] + "." + forged + "." + parts[2]));
    }

    @Test
    void rejectsPayloadSignedWhenTheCertificatesWereNotValid() throws Exception {
        String jws = sign(Map.of("signedDate", 0L), chain("leaf", "inter", "root"));

        assertInvalid(() -> verifier("root").verify(jws));
    }

    @Test
    void rejectsLeafWithoutAppleMarker() throws Exception {
        String jws = sign(Map.of("signedDate", SIGNED_AT), chain("inter", "inter", "root"));

        assertInvalid(() -> verifier("root").verify(jws));
    }

    @Test
    void rejectsChainWithoutIntermediateAndRoot() throws Exception {
        String jws = sign(Map.of("signedDate", SIGNED_AT), chain("leaf"));

        assertInvalid(() -> verifier("root").verify(jws));
    }

    @Test
    void rejectsText() {
        assertInvalid(() -> verifier("root").verify("not-a-jws"));
    }

    @Test
    void enablingWithoutRootCertificatesFailsAtStartup() {
        AppStoreProperties properties = new AppStoreProperties();
        properties.setEnabled(true);

        assertThatThrownBy(() -> new AppStoreJwsVerifier(properties, objectMapper))
                .isInstanceOf(IllegalStateException.class);
    }

    private AppStoreJwsVerifier verifier(String root) {
        AppStoreProperties properties = new AppStoreProperties();
        properties.setEnabled(true);
        properties.setRootCertificates(List.of(resource(root + ".pem")));
        return new AppStoreJwsVerifier(properties, objectMapper);
    }

    private String sign(Map<String, Object> claims, List<Base64> chain) throws Exception {
        JWSObject jws = new JWSObject(
                new JWSHeader.Builder(JWSAlgorithm.ES256).type(JOSEObjectType.JWT).x509CertChain(chain).build(),
                new Payload(objectMapper.writeValueAsString(claims)));
        jws.sign(new ECDSASigner(leafKey()));
        return jws.serialize();
    }

    private String encodePayload(Map<String, Object> claims) throws IOException {
        return Base64URL.encode(objectMapper.writeValueAsBytes(claims)).toString();
    }

    private static List<Base64> chain(String... names) throws Exception {
        CertificateFactory factory = CertificateFactory.getInstance("X.509");
        List<Base64> chain = new ArrayList<>();
        for (String name : names) {
            try (InputStream in = AppStoreJwsVerifierTest.class.getResourceAsStream("/appstore/" + name + ".pem")) {
                chain.add(Base64.encode(((X509Certificate) factory.generateCertificate(in)).getEncoded()));
            }
        }
        return chain;
    }

    private static ECPrivateKey leafKey() throws Exception {
        String pem = resource("leaf-key.pem").replaceAll("-----[A-Z ]+-----", "").replaceAll("\\s", "");
        return (ECPrivateKey) KeyFactory.getInstance("EC")
                .generatePrivate(new PKCS8EncodedKeySpec(java.util.Base64.getDecoder().decode(pem)));
    }

    private static String resource(String name) {
        try (InputStream in = AppStoreJwsVerifierTest.class.getResourceAsStream("/appstore/" + name)) {
            return new String(in.readAllBytes(), StandardCharsets.US_ASCII);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void assertInvalid(ThrowingCallable call) {
        assertThatThrownBy(call)
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getErrorCode())
                .isEqualTo(ErrorCode.IAP_INVALID_PURCHASE);
    }
}
