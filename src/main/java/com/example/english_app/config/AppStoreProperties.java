package com.example.english_app.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;
import org.springframework.validation.annotation.Validated;

import java.util.ArrayList;
import java.util.List;

@Getter
@Setter
@Validated
@Component
@ConfigurationProperties(prefix = "app-store")
public class AppStoreProperties {

    /** When false, the App Store endpoints answer IAP_STORE_UNAVAILABLE. */
    private boolean enabled = false;

    /** iOS bundle identifier of the app; signed transactions for any other bundle are rejected. */
    private String bundleId;

    /** Apple ID of the app in App Store Connect; checked on production notifications when set. */
    private Long appAppleId;

    /** Salt of the appAccountToken UUID, so the raw user id is never sent to Apple. */
    private String accountTokenSalt = "";

    /** Accept Sandbox transactions (TestFlight, sandbox testers). Production only counts real purchases. */
    private boolean allowSandbox = false;

    /**
     * Apple root certificates the x5c chain of every signed payload must end in (Apple Root CA - G3), as PEM text
     * or base64 DER. Taken from https://www.apple.com/certificateauthority/.
     */
    private List<String> rootCertificates = new ArrayList<>();

    /** Files holding the same certificates (.cer or .pem), used in addition to rootCertificates. */
    private List<String> rootCertificatePaths = new ArrayList<>();
}
