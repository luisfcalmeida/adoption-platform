package io.github.luisfcalmeida.adoptionplatform.config;

import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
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
    void publicReadNeedsNoLoginOrToken() {
        Operation operation = operationWith("200");

        OpenApiConfig.addSecurity("/api/animals", PathItem.HttpMethod.GET, operation);

        assertThat(operation.getResponses()).doesNotContainKeys("401", "403");
        assertThat(operation.getSecurity()).isNull();
    }

    @Test
    void publicWriteNeedsOnlyTheCsrfToken() {
        Operation operation = operationWith("201");

        OpenApiConfig.addSecurity("/api/animals/{animalId}/applications", PathItem.HttpMethod.POST, operation);

        assertThat(operation.getResponses()).containsKey("403").doesNotContainKey("401");
        assertThat(operation.getSecurity()).singleElement().satisfies(requirement ->
                assertThat(requirement).containsOnlyKeys(OpenApiConfig.CSRF_SCHEME));
    }

    @Test
    void protectedWriteNeedsTheSessionAndTheCsrfToken() {
        Operation operation = operationWith("204");

        OpenApiConfig.addSecurity("/api/animals/{id}", PathItem.HttpMethod.DELETE, operation);

        assertThat(operation.getResponses()).containsKeys("401", "403");
        assertThat(operation.getSecurity()).singleElement().satisfies(requirement ->
                assertThat(requirement).containsOnlyKeys(OpenApiConfig.SESSION_SCHEME, OpenApiConfig.CSRF_SCHEME));
    }

    @Test
    void logoutIsDocumentedAndErrorsGetTheErrorResponseSchema() {
        OpenAPI openApi = new OpenAPI().paths(new Paths());

        new OpenApiConfig().standardErrorResponses().customise(openApi);

        Operation logout = openApi.getPaths().get(OpenApiConfig.LOGOUT_PATH).getPost();
        assertThat(logout.getResponses()).containsKeys("204", "403", "429", "500").doesNotContainKey("401");
        assertThat(schemaRef(logout, "403")).isEqualTo("#/components/schemas/ErrorResponse");
    }

    @Test
    void pathsOutsideTheApiHaveNoRateLimit() {
        Operation operation = operationWith("200");

        OpenApiConfig.addStandardErrors("/images/buddy.jpg", operation);

        assertThat(operation.getResponses()).doesNotContainKey("429");
    }
}
