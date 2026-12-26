package com.vidacruz.triage.infrastructure.web;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import io.swagger.v3.oas.models.servers.Server;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.server.WebFilter;
import reactor.core.scheduler.Schedulers;

@Configuration(proxyBeanMethods = false)
class OpenApiConfig {

    private static final String API_KEY = "apiKey";

    @Bean
    OpenAPI openApi() {
        var apiKey = new SecurityScheme()
                .type(SecurityScheme.Type.APIKEY)
                .in(SecurityScheme.In.HEADER)
                .name(SecurityConfig.API_KEY_HEADER);
        return new OpenAPI()
                .info(new Info()
                        .title("VidaCruz: Triage")
                        .description("Registro, clasificación y seguimiento de pacientes."
                                + " Usa el botón Authorize para escribir la API key.")
                        .version("1"))
                // Relative, because behind the gateway the service does not know its public address.
                .servers(List.of(new Server().url("/")))
                .components(new Components().addSecuritySchemes(API_KEY, apiKey))
                .addSecurityItem(new SecurityRequirement().addList(API_KEY));
    }

    /** Spring looks for the Swagger UI files inside a JAR, which blocks the thread that serves the request. */
    @Bean
    WebFilter swaggerFilesOutsideEventLoop() {
        return (exchange, chain) -> {
            var path = exchange.getRequest().getPath().value();
            var response = chain.filter(exchange);
            return path.startsWith("/triage/swagger-ui/")
                    ? response.subscribeOn(Schedulers.boundedElastic())
                    : response;
        };
    }
}
