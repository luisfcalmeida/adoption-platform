package io.github.luisfcalmeida.adoptionplatform.config;

import io.github.luisfcalmeida.adoptionplatform.dto.ErrorResponse;
import io.swagger.v3.core.converter.AnnotatedType;
import io.swagger.v3.core.converter.ModelConverters;
import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.PathItem;
import io.swagger.v3.oas.models.Paths;
import io.swagger.v3.oas.models.headers.Header;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.IntegerSchema;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.media.Schema;
import io.swagger.v3.oas.models.responses.ApiResponse;
import io.swagger.v3.oas.models.responses.ApiResponses;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springdoc.core.customizers.OpenApiCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.List;
import java.util.Set;

/**
 * Swagger / OpenAPI documentation.
 * <p>
 * Each endpoint documents its own status codes with {@code @ApiResponse}. The customizer below adds the errors
 * that can happen on any endpoint, the 401/403 of the security rules (see {@code SecurityConfig}), the logout
 * endpoint (handled by Spring Security, not a controller), and gives every error response the {@link ErrorResponse} schema.
 */
@Configuration
public class OpenApiConfig {

    private static final String ERROR_SCHEMA = "ErrorResponse";
    private static final String ANY_MEDIA_TYPE = "*/*";
    static final String SESSION_SCHEME = "session";
    static final String CSRF_SCHEME = "csrf";
    static final String LOGOUT_PATH = "/api/auth/logout";

    /** Operations anyone may call; keep in step with SecurityConfig. Everything else under /api needs a login. */
    private static final Set<String> PUBLIC_OPERATIONS = Set.of(
            "GET /api/animals", "GET /api/animals/{id}", "POST /api/animals/{animalId}/applications",
            "GET /api/auth/csrf", "POST /api/auth/login", "POST " + LOGOUT_PATH);

    @Bean
    public OpenAPI apiInfo() {
        return new OpenAPI().info(new Info()
                .title("Animal Adoption Platform API")
                .version("1.0")
                .description("""
                        Connects animal rescue associations with people looking to adopt.

                        Every error uses the same JSON format (`ErrorResponse`). Each client IP can make up to 120 \
                        API requests per minute, submit up to 10 applications per hour and try to log in 10 times \
                        per 15 minutes; each account also accepts 10 password attempts and 5 TOTP codes per 15 \
                        minutes. Over a \
                        limit the API answers 429 with a `Retry-After` header.

                        **Authentication.** Browsing animals and applying to adopt need no account. Associations \
                        log in with `POST /api/auth/login`, which starts a session held in the `__Host-SESSION` \
                        cookie (HttpOnly, Secure). Sessions end after 30 minutes without requests, 12 hours after \
                        login, or at logout.

                        **Two steps.** The password alone gives no access: the login answer's `nextStep` says what \
                        comes next. `CHANGE_PASSWORD`: change the operator's initial password. `SET_UP_TOTP`: add \
                        the account to an authenticator app (`POST /api/auth/totp/setup`, then \
                        `/api/auth/totp/setup/confirm` with a first code). `ENTER_TOTP_CODE`: send the app's \
                        6-digit code to `POST /api/auth/totp`. Each code works once.

                        **Sessions.** Up to 10 per account (a new login ends the least recently used). \
                        `GET /api/auth/sessions` lists them; ending one or all others needs the password again. \
                        Changing the password ends every other session.

                        **CSRF.** Every POST, PUT, PATCH and DELETE, including login and applications, needs the \
                        CSRF token: call `GET /api/auth/csrf`, then send the value of the `__Host-XSRF-TOKEN` \
                        cookie in the `X-XSRF-TOKEN` header. The token changes at login and logout, so fetch it \
                        again after either."""))
                .components(new Components()
                        .addSecuritySchemes(SESSION_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.COOKIE).name("__Host-SESSION")
                                .description("Session cookie set by POST /api/auth/login"))
                        .addSecuritySchemes(CSRF_SCHEME, new SecurityScheme()
                                .type(SecurityScheme.Type.APIKEY).in(SecurityScheme.In.HEADER).name("X-XSRF-TOKEN")
                                .description("Value of the __Host-XSRF-TOKEN cookie set by GET /api/auth/csrf")));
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
                openApi.setPaths(new Paths());
            }
            openApi.getPaths().addPathItem(LOGOUT_PATH, new PathItem().post(logoutOperation()));
            openApi.getPaths().forEach((path, pathItem) ->
                    pathItem.readOperationsMap().forEach((method, operation) -> {
                        addSecurity(path, method, operation);
                        addStandardErrors(path, operation);
                    }));
        };
    }

    private static Operation logoutOperation() {
        return new Operation()
                .addTagsItem("Authentication")
                .summary("Log out: ends the session and clears its cookie")
                .operationId("logout")
                .responses(new ApiResponses()
                        .addApiResponse("204", new ApiResponse().description("Logged out (also when there was no session)")));
    }

    /** The 401/403 and security requirements that SecurityConfig's rules imply for an /api operation. */
    static void addSecurity(String path, PathItem.HttpMethod method, Operation operation) {
        if (!path.startsWith("/api/")) {
            return;
        }
        ApiResponses responses = operation.getResponses();
        if (responses == null) {
            responses = new ApiResponses();
            operation.setResponses(responses);
        }
        boolean changesData = method != PathItem.HttpMethod.GET && method != PathItem.HttpMethod.HEAD;
        boolean isPublic = PUBLIC_OPERATIONS.contains(method + " " + path);

        SecurityRequirement requirement = new SecurityRequirement();
        if (!isPublic) {
            requirement.addList(SESSION_SCHEME);
            responses.putIfAbsent("401", new ApiResponse().description("Not logged in"));
        }
        if (changesData) {
            requirement.addList(CSRF_SCHEME);
        }
        if (!requirement.isEmpty()) {
            operation.setSecurity(List.of(requirement));
        }

        if (!isPublic && !path.startsWith("/api/auth/")) {
            responses.putIfAbsent("403", new ApiResponse().description(changesData
                    ? "Missing or invalid CSRF token, the resource belongs to another association, or the login isn't complete (see `nextStep`)"
                    : "The resource belongs to another association, or the login isn't complete (see `nextStep`)"));
        } else if (changesData) {
            responses.putIfAbsent("403", new ApiResponse().description("Missing or invalid CSRF token"));
        }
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
