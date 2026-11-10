package com.example.english_app.dto.request.classroom;

import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

class CourseRequestValidationTest {

    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validator = Validation.buildDefaultValidatorFactory().getValidator();
    }

    private static CourseRequest request() {
        CourseRequest request = new CourseRequest();
        request.setName("IELTS");
        request.setTeacherId(7L);
        return request;
    }

    private static Set<String> invalidFields(CourseRequest request) {
        Set<ConstraintViolation<CourseRequest>> violations = validator.validate(request);
        return violations.stream().map(v -> v.getPropertyPath().toString()).collect(Collectors.toSet());
    }

    @Test
    void anUpdateMayOmitCapacityActiveFlagAndTheCatalogFields() {
        assertThat(invalidFields(request())).isEmpty();
    }

    @Test
    void thumbnailMustBeEmptyOrAnHttpsUrlWithoutWhitespace() {
        for (String ok : new String[]{"", "https://res.cloudinary.com/demo/image/upload/a.png"}) {
            CourseRequest request = request();
            request.setThumbnailUrl(ok);
            assertThat(invalidFields(request)).as(ok).isEmpty();
        }
        for (String bad : new String[]{"http://insecure.example.com/a.png", "javascript:alert(1)", "https://a b.com/x.png",
                "data:image/png;base64,AAAA", " https://example.com/a.png"}) {
            CourseRequest request = request();
            request.setThumbnailUrl(bad);
            assertThat(invalidFields(request)).as(bad).containsExactly("thumbnailUrl");
        }
    }

    @Test
    void lengthsAndRangesAreBounded() {
        CourseRequest request = request();
        request.setShortDescription("x".repeat(301));
        request.setThumbnailUrl("https://example.com/" + "a".repeat(500));
        request.setFeaturedOrder((short) 1000);
        request.setMaxStudents((short) 501);

        assertThat(invalidFields(request))
                .containsExactlyInAnyOrder("shortDescription", "thumbnailUrl", "featuredOrder", "maxStudents");

        request.setShortDescription("x".repeat(300));
        request.setThumbnailUrl(null);
        request.setFeaturedOrder((short) 0);
        request.setMaxStudents((short) 1);
        assertThat(invalidFields(request)).isEmpty();
    }
}
