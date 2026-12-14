package io.github.luisfcalmeida.adoptionplatform.config;

import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.parameters.RequestBody;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class OpenApiConfigTest {

    private static Operation operationWith(String... codes) {
        ApiResponses responses = new ApiResponses();
        for (String code : codes) {
            // What springdoc produces: the success type under "*/*", even for error codes.
            responses.addApiResponse(code, new ApiResponse().description(code).content(new Content()
                    .addMediaType("*/*", new MediaType().schema(new Schema<>().$ref("#/components/schemas/AnimalResponse")))));
        }
        return new Operation().responses(responses);
    }

    private static String schemaRef(Operation operation, String code) {
        return operation.getResponses().get(code).getContent().get("application/json").getSchema().get$ref();
    }

    @Test
    void apiOperationsGet429And500() {
        Operation operation = operationWith("200");

        OpenApiConfig.addStandardErrors("/api/animals", operation);

        assertThat(operation.getResponses()).containsKeys("200", "429", "500").doesNotContainKeys("413", "415");
        assertThat(operation.getResponses().get("429").getHeaders()).containsKey("Retry-After");
    }

    @Test
    void operationsWithABodyAlsoGet413And415() {
        Operation operation = operationWith("201").requestBody(new RequestBody());

        OpenApiConfig.addStandardErrors("/api/animals", operation);

        assertThat(operation.getResponses()).containsKeys("413", "415");
    }

    @Test
    void everyErrorUsesTheErrorResponseSchemaAndSuccessIsJson() {
        Operation operation = operationWith("200", "404");

        OpenApiConfig.addStandardErrors("/api/animals/{id}", operation);

        assertThat(schemaRef(operation, "404")).isEqualTo("#/components/schemas/ErrorResponse");
        assertThat(schemaRef(operation, "500")).isEqualTo("#/components/schemas/ErrorResponse");
        assertThat(schemaRef(operation, "200")).isEqualTo("#/components/schemas/AnimalResponse");
        assertThat(operation.getResponses().get("200").getContent()).doesNotContainKey("*/*");
    }

    @Test
    void pathsOutsideTheApiHaveNoRateLimit() {
        Operation operation = operationWith("200");

        OpenApiConfig.addStandardErrors("/images/buddy.jpg", operation);

        assertThat(operation.getResponses()).doesNotContainKey("429");
    }
}
