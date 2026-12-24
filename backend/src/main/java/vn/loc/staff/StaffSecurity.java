package vn.loc.staff;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.AnonymousAuthenticationFilter;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import vn.loc.shared.ApiException;

/** Employees have their own tokens. A customer's token is worth nothing here, and theirs is worth nothing elsewhere. */
@Configuration
class StaffSecurity {

    private static final String BEARER = "Bearer ";

    @Bean
    @Order(3)
    SecurityFilterChain staffApi(HttpSecurity http, StaffSessions sessions,
            @Qualifier("handlerExceptionResolver") HandlerExceptionResolver errors) throws Exception {
        return http
                .securityMatcher("/api/v1/staff/**")
                .authorizeHttpRequests(requests -> requests
                        .requestMatchers("/api/v1/staff/auth/**").permitAll()
                        .anyRequest().authenticated())
                .addFilterBefore(new TokenFilter(sessions, errors), AnonymousAuthenticationFilter.class)
                .exceptionHandling(handling -> handling.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .csrf(AbstractHttpConfigurer::disable)
                .build();
    }

    static Optional<String> token(HttpServletRequest request) {
        return Optional.ofNullable(request.getHeader(HttpHeaders.AUTHORIZATION))
                .filter(header -> header.startsWith(BEARER)).map(header -> header.substring(BEARER.length()));
    }

    private static class TokenFilter extends OncePerRequestFilter {

        private final StaffSessions sessions;
        private final HandlerExceptionResolver errors;

        TokenFilter(StaffSessions sessions, HandlerExceptionResolver errors) {
            this.sessions = sessions;
            this.errors = errors;
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
                throws ServletException, IOException {
            Optional<String> token = token(request);
            if (token.isPresent()) {
                try {
                    SecurityContext context = SecurityContextHolder.createEmptyContext();
                    context.setAuthentication(new StaffAuthentication(sessions.authenticate(token.get())));
                    SecurityContextHolder.setContext(context);
                } catch (ApiException e) {
                    errors.resolveException(request, response, null, e);
                    return;
                }
            }
            chain.doFilter(request, response);
        }
    }
}
