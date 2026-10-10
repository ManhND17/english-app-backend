package com.example.english_app.service.integration;

import com.example.english_app.exception.ErrorCode;
import com.example.english_app.service.storage.FileContentValidator;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.InetSocketAddress;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.mock;

class ImageGenerationServiceTest {
    HttpServer server;
    final ImageGenerationService service =
            new ImageGenerationService(mock(CloudinaryService.class), new FileContentValidator());

    @BeforeEach void start() throws Exception {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
    }

    @AfterEach void stop() {
        server.stop(0);
    }

    String serve(int status, String contentType, byte[] body) {
        server.createContext("/img", exchange -> {
            exchange.getResponseHeaders().add("Content-Type", contentType);
            exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
            if (body.length > 0) exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return "http://127.0.0.1:" + server.getAddress().getPort() + "/img";
    }

    static byte[] png() throws Exception {
        var out = new ByteArrayOutputStream();
        ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", out);
        return out.toByteArray();
    }

    @Test void promptKeepsTheOriginalWordingAndIsFullyEncoded() {
        assertThat(ImageGenerationService.imageUrl("rock & roll?", "Music/Art"))
                .isEqualTo("https://image.pollinations.ai/prompt/flat%20vector%20icon%20of%20rock%20%26%20roll%3F"
                        + "%20in%20the%20context%20of%20Music%2FArt%2C%20white%20background");
    }

    @Test void publicIdCannotCreateFolders() {
        assertThat(ImageGenerationService.slug(" AC/DC ")).isEqualTo("ac_dc");
        assertThat(ImageGenerationService.slug("../..")).isEqualTo("word");
    }

    @Test void validImageIsAccepted() throws Exception {
        byte[] png = png();
        assertThat(service.download(serve(200, "image/png", png))).isEqualTo(png);
    }

    @Test void paymentRequiredIsReportedAsRejectedNotAsAnImage() {
        String url = serve(402, "application/json", "{}".getBytes());
        assertThatThrownBy(() -> service.download(url))
                .extracting("errorCode").isEqualTo(ErrorCode.IMAGE_PROVIDER_REJECTED);
    }

    @Test void nonImageBodyIsNeverUploaded() {
        String url = serve(200, "text/html", "<html>error</html>".getBytes());
        assertThatThrownBy(() -> service.download(url))
                .extracting("errorCode").isEqualTo(ErrorCode.VOCABULARY_GENERATION_FAILED);
    }

    @Test void bytesThatOnlyClaimToBeAnImageAreRejected() {
        String url = serve(200, "image/png", "not really a png".getBytes());
        assertThatThrownBy(() -> service.download(url))
                .extracting("errorCode").isEqualTo(ErrorCode.VOCABULARY_GENERATION_FAILED);
    }

    @Test void oversizedImageIsRejected() {
        String url = serve(200, "image/jpeg", new byte[ImageGenerationService.MAX_IMAGE_BYTES + 10]);
        assertThatThrownBy(() -> service.download(url))
                .extracting("errorCode").isEqualTo(ErrorCode.VOCABULARY_GENERATION_FAILED);
    }
}
