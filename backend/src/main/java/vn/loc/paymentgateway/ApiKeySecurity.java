package vn.loc.paymentgateway;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import vn.loc.shared.ApiException;

/** Requests with an API key get their own rules: a key reaches the shop API and nothing else. */
@Configuration
class ApiKeySecurity {

    private static final String BEARER_KEY = "Bearer " + ApiKeys.START;

    @Bean
    @Order(2)
    SecurityFilterChain merchantApi(HttpSecurity http, ApiKeys keys,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return http
                .securityMatcher(ApiKeySecurity::hasKey)
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/v1/payment-requests/**", "/api/v1/refunds/**", "/api/v1/settlements/**").authenticated()
                        .anyRequest().denyAll())
                .addFilterBefore(new KeyFilter(keys, errors), AnonymousAuthenticationFilter.class)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    private static boolean hasKey(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        return header != null && header.startsWith(BEARER_KEY);
    }

    private static class KeyFilter extends OncePerRequestFilter {

        private final ApiKeys keys;
        private final HandlerExceptionResolver errors;

        KeyFilter(ApiKeys keys, HandlerExceptionResolver errors) {
            this.keys = keys;
            this.errors = errors;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            try {
                String key = request.getHeader(HttpHeaders.AUTHORIZATION).substring("Bearer ".length());
                SecurityContext context = SecurityContextHolder.createEmptyContext();
                context.setAuthentication(keys.authenticate(key));
                SecurityContextHolder.setContext(context);
            } catch (ApiException e) {
                errors.resolveException(request, response, null, e);
                return;
            }
            chain.doFilter(request, response);
        }
    }
}
