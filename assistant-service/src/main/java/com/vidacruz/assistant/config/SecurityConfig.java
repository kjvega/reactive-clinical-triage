package com.vidacruz.assistant.config;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.authentication.ReactiveAuthenticationManager;
import org.springframework.security.config.annotation.web.reactive.EnableWebFluxSecurity;
import org.springframework.security.config.web.server.SecurityWebFiltersOrder;
import org.springframework.security.config.web.server.ServerHttpSecurity;
import org.springframework.security.core.authority.AuthorityUtils;
import org.springframework.security.web.authentication.preauth.PreAuthenticatedAuthenticationToken;
import org.springframework.security.web.server.SecurityWebFilterChain;
import org.springframework.security.web.server.ServerAuthenticationEntryPoint;
import org.springframework.security.web.server.authentication.AuthenticationWebFilter;
import org.springframework.security.web.server.authentication.ServerAuthenticationEntryPointFailureHandler;
import reactor.core.publisher.Mono;

@Configuration(proxyBeanMethods = false)
@EnableWebFluxSecurity
class SecurityConfig {

    static final String API_KEY_HEADER = "X-API-Key";

    private static final int MIN_KEY_LENGTH = 16;

    @Bean
    SecurityWebFilterChain securityFilterChain(
            ServerHttpSecurity http, @Value("${assistant.api-key}") String apiKey, ObjectMapper json) {
        var unauthorized = unauthorizedResponse(json);
        return http
                // Sin sesiones ni cookies no hay riesgo de CSRF.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .authorizeExchange(routes -> routes
                        .pathMatchers("/actuator/health/**").permitAll()
                        .pathMatchers("/asistente/docs/**", "/asistente/swagger-ui/**").permitAll()
                        .anyExchange().authenticated())
                .addFilterAt(apiKeyFilter(apiKey, unauthorized), SecurityWebFiltersOrder.AUTHENTICATION)
                .exceptionHandling(violations -> violations.authenticationEntryPoint(unauthorized))
                .build();
    }

    private AuthenticationWebFilter apiKeyFilter(String apiKey, ServerAuthenticationEntryPoint unauthorized) {
        var filter = new AuthenticationWebFilter(authenticatorFor(apiKey));
        filter.setServerAuthenticationConverter(exchange ->
                Mono.justOrEmpty(exchange.getRequest().getHeaders().getFirst(API_KEY_HEADER))
                        .map(key -> new PreAuthenticatedAuthenticationToken("api-client", key)));
        filter.setAuthenticationFailureHandler(new ServerAuthenticationEntryPointFailureHandler(unauthorized));
        return filter;
    }

    private ReactiveAuthenticationManager authenticatorFor(String apiKey) {
        if (apiKey.length() < MIN_KEY_LENGTH) {
            throw new IllegalArgumentException(
                    "assistant.api-key must have at least %d characters".formatted(MIN_KEY_LENGTH));
        }
        var expected = apiKey.getBytes(StandardCharsets.UTF_8);
        return request -> {
            var received = request.getCredentials().toString().getBytes(StandardCharsets.UTF_8);
            // Comparación en tiempo constante, para que la duración no revele cuántos caracteres coinciden.
            if (!MessageDigest.isEqual(expected, received)) {
                return Mono.error(new BadCredentialsException("Invalid API key"));
            }
            return Mono.just(new PreAuthenticatedAuthenticationToken(
                    request.getPrincipal(), null, AuthorityUtils.NO_AUTHORITIES));
        };
    }

    private ServerAuthenticationEntryPoint unauthorizedResponse(ObjectMapper json) {
        return (exchange, error) -> Mono.fromCallable(() -> json.writeValueAsBytes(ProblemDetail.forStatusAndDetail(
                        HttpStatus.UNAUTHORIZED, "Falta la cabecera " + API_KEY_HEADER + " o su valor no es válido")))
                .flatMap(body -> {
                    var response = exchange.getResponse();
                    response.setStatusCode(HttpStatus.UNAUTHORIZED);
                    response.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
                    return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
                });
    }
}
