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
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;
import java.time.Clock;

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
            "/actuator/health",
            "/images/**"
    };

    /** 로그인 없이 부를 수 있는 POST (api.md 1.1).*/
    private static final String[] PUBLIC_POST = {
            "/api/auth/login",
            "/api/auth/refresh",
            "/api/auth/admin/login",
            "/api/auth/admin/refresh",
            "/api/auth/admin/logout",
            "/api/auth/signup",
            "/api/auth/logout"
    };

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   @Qualifier("handlerExceptionResolver")HandlerExceptionResolver exceptionResolver,
                                                   JwtProvider jwtProvider,
                                                   AuthLimitProperties authLimitProperties,
                                                   Clock clock) throws Exception {
        http
                .csrf(AbstractHttpConfigurer::disable)
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)
                .logout(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // ★ JWT 필터를 Security 필터 줄에 끼운다.
                // UsernamePasswordAuthenticationFilter(아이디·비밀번호 폼 로그인 필터) "앞"에 둔다.
                // 폼 로그인은 꺼 놨지만, 이 이름이 "인증을 처리하는 자리"의 기준점으로 쓰인다.
                // 이 위치여야 아래 authorizeHttpRequests 규칙이 검사하기 전에 SecurityContext가 채워진다.
                // new로 만드는 이유는 JwtAuthenticationFilter의 주석 참고 (두 번 실행 방지).
                .addFilterBefore(new JwtAuthenticationFilter(jwtProvider), UsernamePasswordAuthenticationFilter.class)
                // 요청 수 제한은 JWT 필터보다 "앞"에 둔다. 막을 요청이면 토큰 검사도 하지 않는다.
                // 기준이 되는 필터(jwtFilter)가 먼저 등록되어 있어야 그 앞에 끼울 수 있어서, 이 줄이 위 줄보다 아래에 있다.
                .addFilterBefore(new AuthRateLimitFilter(authLimitProperties, clock, exceptionResolver),
                        JwtAuthenticationFilter.class)

                .authorizeHttpRequests(auth -> auth
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.GET, PUBLIC_GET).permitAll()
                        .requestMatchers(HttpMethod.POST, PUBLIC_POST).permitAll()
                        .requestMatchers("/api/admin/**").hasRole("ADMIN")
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
