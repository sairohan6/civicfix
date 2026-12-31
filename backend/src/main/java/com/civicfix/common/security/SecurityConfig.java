package com.civicfix.common.security;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.converter.Converter;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.InvalidBearerTokenException;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.servlet.HandlerExceptionResolver;

@Configuration
class SecurityConfig {

    @Bean
    SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            AccountCheck accounts,
            @Value("${springdoc.api-docs.enabled}") boolean showApiDocs,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver resolver) {
        // Security errors happen before any controller, so hand them to the global exception handler.
        AuthenticationEntryPoint entryPoint = (request, response, e) ->
                resolver.resolveException(request, response, null, e);
        AccessDeniedHandler deniedHandler = (request, response, e) ->
                resolver.resolveException(request, response, null, e);

        // Off everywhere except in development, see application-dev.yaml.
        String[] apiDocs = showApiDocs
                ? new String[] {"/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html"} : new String[0];

        return http
                // The API authenticates with a bearer header, which other sites cannot attach. The only
                // cookie is the refresh cookie, and SameSite=Strict keeps it off cross-site requests.
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .formLogin(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/register", "/api/v1/auth/login",
                                "/api/v1/auth/refresh", "/api/v1/auth/logout").permitAll()
                        .requestMatchers(HttpMethod.GET, "/actuator/health", "/api/v1/categories",
                                "/api/v1/public/issues", "/api/v1/public/issues/*", "/api/v1/public/photos/*",
                                "/api/v1/public/totals").permitAll()
                        .requestMatchers(apiDocs).permitAll()
                        .anyRequest().authenticated())
                .oauth2ResourceServer(o -> o
                        .jwt(j -> j.jwtAuthenticationConverter(authentication(accounts)))
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .exceptionHandling(e -> e
                        .authenticationEntryPoint(entryPoint)
                        .accessDeniedHandler(deniedHandler))
                .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    /**
     * The signature says the token is ours. This also asks whether the account still accepts it, so a
     * disabled account or a new password takes effect now and not when the token runs out.
     */
    private static Converter<Jwt, AbstractAuthenticationToken> authentication(AccountCheck accounts) {
        JwtAuthenticationConverter roles = roleConverter();
        return jwt -> {
            Object version = jwt.getClaim(CurrentUser.SESSION_VERSION);
            if (!(version instanceof Number n) || !accounts.isCurrent(CurrentUser.id(jwt), n.longValue())) {
                throw new InvalidBearerTokenException("The session has ended");
            }
            return roles.convert(jwt);
        };
    }

    private static JwtAuthenticationConverter roleConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
