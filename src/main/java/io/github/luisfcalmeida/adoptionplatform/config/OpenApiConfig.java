package io.github.luisfcalmeida.adoptionplatform.config;

import io.github.luisfcalmeida.adoptionplatform.dto.ErrorResponse;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI documentation.
 * <p>
 * Each endpoint documents its own status codes with {@code @ApiResponse}. The customizer below adds the errors
 * that can happen on any endpoint, and gives every error response the {@link ErrorResponse} schema.
 */
@Configuration
public class OpenApiConfig {

    private static final String ERROR_SCHEMA = "ErrorResponse";
    private static final String ANY_MEDIA_TYPE = "*/*";

    @Bean
    public OpenAPI apiInfo() {
        return new OpenAPI().info(new Info()
                .title("Animal Adoption Platform API")
                .version("1.0")
                .description("""
                        Connects animal rescue associations with people looking to adopt.

                        Every error uses the same JSON format (`ErrorResponse`). Each client IP can make up to 120 \
                        API requests per minute and submit up to 10 applications per hour; over a limit the API \
                        answers 429 with a `Retry-After` header."""));
    }

    @Bean
    public OpenApiCustomizer standardErrorResponses() {
        return openApi -> {
            if (openApi.getComponents() == null) {
                openApi.setComponents(new Components());
            }
            ModelConverters.getInstance().readAll(new AnnotatedType(ErrorResponse.class))
                    .forEach(openApi.getComponents()::addSchemas);

            if (openApi.getPaths() == null) {
                return;
            }
            openApi.getPaths().forEach((path, pathItem) ->
                    pathItem.readOperations().forEach(operation -> addStandardErrors(path, operation)));
        };
    }

    static void addStandardErrors(String path, Operation operation) {
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            responses = new ApiResponses();
            operation.setResponses(responses);
        }
        if (operation.getRequestBody() != null) {
            responses.putIfAbsent("413", new ApiResponse().description("Request body larger than 64 KB"));
            responses.putIfAbsent("415", new ApiResponse().description("Request body isn't JSON"));
        }
        if (path.startsWith("/api/")) {
            responses.putIfAbsent("429", new ApiResponse()
                    .description("Too many requests from this IP; wait the number of seconds in `Retry-After`")
                    .addHeaderObject("Retry-After", new Header()
                            .description("Seconds to wait before trying again")
                            .schema(new IntegerSchema())));
        }
        responses.putIfAbsent("500", new ApiResponse()
                .description("Unexpected error (for example, the database is unreachable); no details are exposed"));

        responses.forEach((code, response) -> {
            if (code.startsWith("4") || code.startsWith("5")) {
                // Every error in this API is an ErrorResponse. Springdoc would otherwise reuse the method's
                // success type for error codes declared with @ApiResponse.
                response.setContent(json(new Schema<>().$ref("#/components/schemas/" + ERROR_SCHEMA)));
            } else if (response.getContent() != null && response.getContent().containsKey(ANY_MEDIA_TYPE)) {
                // Springdoc says "*/*" when a method doesn't declare what it produces; the API always answers JSON.
                response.setContent(json(response.getContent().get(ANY_MEDIA_TYPE).getSchema()));
            }
        });
    }

    private static Content json(Schema<?> schema) {
        return new Content().addMediaType(org.springframework.http.MediaType.APPLICATION_JSON_VALUE,
                new MediaType().schema(schema));
    }
}
