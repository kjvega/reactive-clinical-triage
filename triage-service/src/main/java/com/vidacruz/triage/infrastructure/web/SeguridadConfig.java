package com.vidacruz.triage.infrastructure.web;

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
class SeguridadConfig {

    static final String CABECERA = "X-API-Key";

    private static final int LONGITUD_MINIMA = 16;

    @Bean
    SecurityWebFilterChain seguridad(
            ServerHttpSecurity http, @Value("${triage.api-key}") String apiKey, ObjectMapper json) {
        var noAutorizado = respuestaNoAutorizado(json);
        return http
                // Sin sesiones ni cookies no hay riesgo de CSRF.
                .csrf(ServerHttpSecurity.CsrfSpec::disable)
                .httpBasic(ServerHttpSecurity.HttpBasicSpec::disable)
                .formLogin(ServerHttpSecurity.FormLoginSpec::disable)
                .logout(ServerHttpSecurity.LogoutSpec::disable)
                .authorizeExchange(rutas -> rutas
                        .pathMatchers("/actuator/health/**").permitAll()
                        .anyExchange().authenticated())
                .addFilterAt(filtroApiKey(apiKey, noAutorizado), SecurityWebFiltersOrder.AUTHENTICATION)
                .exceptionHandling(errores -> errores.authenticationEntryPoint(noAutorizado))
                .build();
    }

    private AuthenticationWebFilter filtroApiKey(String apiKey, ServerAuthenticationEntryPoint noAutorizado) {
        var filtro = new AuthenticationWebFilter(validadorDe(apiKey));
        filtro.setServerAuthenticationConverter(intercambio ->
                Mono.justOrEmpty(intercambio.getRequest().getHeaders().getFirst(CABECERA))
                        .map(clave -> new PreAuthenticatedAuthenticationToken("cliente-api", clave)));
        filtro.setAuthenticationFailureHandler(new ServerAuthenticationEntryPointFailureHandler(noAutorizado));
        return filtro;
    }

    private ReactiveAuthenticationManager validadorDe(String apiKey) {
        if (apiKey.length() < LONGITUD_MINIMA) {
            throw new IllegalArgumentException(
                    "triage.api-key debe tener al menos %d caracteres".formatted(LONGITUD_MINIMA));
        }
        var esperada = apiKey.getBytes(StandardCharsets.UTF_8);
        return solicitud -> {
            var recibida = solicitud.getCredentials().toString().getBytes(StandardCharsets.UTF_8);
            // Compara en tiempo constante para no revelar cuántos caracteres coinciden.
            if (!MessageDigest.isEqual(esperada, recibida)) {
                return Mono.error(new BadCredentialsException("API key inválida"));
            }
            return Mono.just(new PreAuthenticatedAuthenticationToken(
                    solicitud.getPrincipal(), null, AuthorityUtils.NO_AUTHORITIES));
        };
    }

    private ServerAuthenticationEntryPoint respuestaNoAutorizado(ObjectMapper json) {
        return (intercambio, error) -> Mono.fromCallable(() -> json.writeValueAsBytes(ProblemDetail.forStatusAndDetail(
                        HttpStatus.UNAUTHORIZED, "Falta la cabecera " + CABECERA + " o su valor no es válido")))
                .flatMap(cuerpo -> {
                    var respuesta = intercambio.getResponse();
                    respuesta.setStatusCode(HttpStatus.UNAUTHORIZED);
                    respuesta.getHeaders().setContentType(MediaType.APPLICATION_PROBLEM_JSON);
                    return respuesta.writeWith(Mono.just(respuesta.bufferFactory().wrap(cuerpo)));
                });
    }
}
