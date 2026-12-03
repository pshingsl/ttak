package com.ttak.common.security;

import jakarta.servlet.DispatcherType;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.servlet.HandlerExceptionResolver;

/**
 * 누가 어떤 API를 부를 수 있는지 정하는 곳 (api.md 1.1, 1.2).
 * 공개 API 목록은 이 클래스에만 둔다. JWT 필터 같은 다른 곳에 제외 경로를 따로 두지 않는다.
 * 401, 403도 GlobalExceptionHandler로 넘겨서 API 명세 1.3 형식으로 응답한다.
 */
@Configuration
public class SecurityConfig {

    /** 로그인 없이 부를 수 있는 GET (api.md1.1). */
    private static final String[] PUBLIC_GET = {
            "/api/products",
            "/api/products/*",
            "/api/categories",
            "/api/auth/login-ids/*/exists",
            "/actuator/health"
    };

    /** 로그인 없이 부를 수 있는 POST (api.md 1.1).*/
    private static final String[] PUBLIC_POST = {
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/admin/login",
            "/api/auth/signup"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   @Qualifier("handlerExceptionResolver")HandlerExceptionResolver exceptionResolver) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
                        .requestMatchers("/api/auth/logout").authenticated()
                        .requestMatchers("/api/**").hasRole("MEMBER")
                        .anyRequest().denyAll())
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint((request, response, e) ->
                                exceptionResolver.resolveException(request, response, null, e))
                                .accessDeniedHandler((request, response, e) ->
                                        exceptionResolver.resolveException(request, response, null, e)));

                return http.build();
    }
}
