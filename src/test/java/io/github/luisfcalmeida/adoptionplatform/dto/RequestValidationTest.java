package io.github.luisfcalmeida.adoptionplatform.dto;

import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSex;
import io.github.luisfcalmeida.adoptionplatform.enums.AnimalSpecies;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/** Checks the Bean Validation rules of the request DTOs directly, without Spring. */
class RequestValidationTest {

    private static final Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

    private static CreateAnimalRequest animalWith(String description, String photoUrl) {
        return new CreateAnimalRequest("Buddy", description, photoUrl, AnimalSpecies.DOG, null, AnimalSex.MALE, null, 1L);
    }

    private static CreateApplicationRequest applicationWith(String phone, String message) {
        return new CreateApplicationRequest("Ana Silva", "ana@example.com", phone, message);
    }

    private static <T> Set<String> invalidFields(T request) {
        Set<ConstraintViolation<T>> violations = validator.validate(request);
        return violations.stream()
                .map(violation -> violation.getPropertyPath().toString())
                .collect(java.util.stream.Collectors.toSet());
    }

    @Nested
    class PhotoUrl {

        @ParameterizedTest
        @ValueSource(strings = {
                "https://example.org/photos/buddy.jpg",
                "https://cdn.example.org/a/b.png?size=large",
                "/images/buddy.jpg",
                "/images/my-dog_2.webp"
        })
        void acceptsHttpsUrlsAndBundledImages(String photoUrl) {
            assertThat(invalidFields(animalWith(null, photoUrl))).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {
                "javascript:alert(1)",
                "JAVASCRIPT:alert(1)",
                "data:image/png;base64,AAAA",
                "http://example.org/buddy.jpg",
                "//evil.example/buddy.jpg",
                "ftp://example.org/buddy.jpg",
                "https://",
                "https://example.org/a b.jpg",
                "https://example.org/\"onerror=\"alert(1)",
                " https://example.org/buddy.jpg",
                "/images/../application.properties",
                "/images/sub/buddy.jpg",
                "/images/buddy.svg",
                "/etc/passwd",
                ""
        })
        void rejectsUnsafeOrUnexpectedValues(String photoUrl) {
            assertThat(invalidFields(animalWith(null, photoUrl))).containsExactly("photoUrl");
        }

        @Test
        void isOptional() {
            assertThat(invalidFields(animalWith(null, null))).isEmpty();
        }

        @Test
        void rejectsUrlsLongerThanTheLimit() {
            String longUrl = "https://example.org/" + "a".repeat(ValidationRules.MAX_PHOTO_URL_LENGTH);

            assertThat(invalidFields(animalWith(null, longUrl))).containsExactly("photoUrl");
        }

        @Test
        void sameRuleAppliesWhenUpdating() {
            UpdateAnimalRequest request = new UpdateAnimalRequest(
                    "Buddy", null, "javascript:alert(1)", AnimalSpecies.DOG, null, AnimalSex.MALE, null);

            assertThat(invalidFields(request)).containsExactly("photoUrl");
        }
    }

    @Nested
    class FreeText {

        @Test
        void descriptionAtTheLimitIsAccepted() {
            String description = "a".repeat(ValidationRules.MAX_FREE_TEXT_LENGTH);

            assertThat(invalidFields(animalWith(description, null))).isEmpty();
        }

        @Test
        void descriptionOverTheLimitIsRejected() {
            String description = "a".repeat(ValidationRules.MAX_FREE_TEXT_LENGTH + 1);

            assertThat(invalidFields(animalWith(description, null))).containsExactly("description");
        }

        @Test
        void descriptionOverTheLimitIsRejectedWhenUpdating() {
            UpdateAnimalRequest request = new UpdateAnimalRequest(
                    "Buddy", "a".repeat(ValidationRules.MAX_FREE_TEXT_LENGTH + 1), null, AnimalSpecies.DOG, null, AnimalSex.MALE, null);

            assertThat(invalidFields(request)).containsExactly("description");
        }

        @Test
        void applicationMessageOverTheLimitIsRejected() {
            String message = "a".repeat(ValidationRules.MAX_FREE_TEXT_LENGTH + 1);

            assertThat(invalidFields(applicationWith(null, message))).containsExactly("message");
        }
    }

    @Nested
    class ApplicantPhone {

        @ParameterizedTest
        @ValueSource(strings = {"+351 912 345 678", "912345678", "+351912345678", "123456"})
        void acceptsDigitsWithOptionalPlusAndSingleSpaces(String phone) {
            assertThat(invalidFields(applicationWith(phone, null))).isEmpty();
        }

        @ParameterizedTest
        @ValueSource(strings = {"abc", "+", "12345", "912-345-678", "(+351) 912345678", "912  345 678", " 912345678", "912345678 ", ""})
        void rejectsOtherFormats(String phone) {
            assertThat(invalidFields(applicationWith(phone, null))).containsExactly("applicantPhone");
        }

        @Test
        void isOptional() {
            assertThat(invalidFields(applicationWith(null, null))).isEmpty();
        }
    }
}
