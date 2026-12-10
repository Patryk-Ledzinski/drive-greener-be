package com.drivegreener.drive_greener_be.common.config;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.ServletListenerRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.CorsRegistry;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import org.springframework.web.servlet.mvc.WebContentInterceptor;
import org.springframework.web.util.HttpSessionMutexListener;

import java.net.URI;

@Configuration(proxyBeanMethods = false)
class ApiWebConfiguration implements WebMvcConfigurer {
    private static final String CSRF_HEADER = "X-Drive-Greener-CSRF";
    private final String frontendOrigin;

    ApiWebConfiguration(@Value("${app.frontend-url}") String frontendOrigin) {
        URI origin = URI.create(frontendOrigin);
        if (!("http".equals(origin.getScheme()) || "https".equals(origin.getScheme())) || origin.getHost() == null
                || !origin.getPath().isEmpty() || origin.getUserInfo() != null
                || origin.getQuery() != null || origin.getFragment() != null) {
            throw new IllegalArgumentException("FRONTEND_URL must be an HTTP(S) origin without a path.");
        }
        this.frontendOrigin = frontendOrigin;
    }

    @Bean
    ServletListenerRegistrationBean<HttpSessionMutexListener> sessionMutexListener() {
        return new ServletListenerRegistrationBean<>(new HttpSessionMutexListener());
    }

    @Override
    public void addCorsMappings(CorsRegistry registry) {
        registry.addMapping("/api/**")
                .allowedOrigins(frontendOrigin)
                .allowedMethods("GET", "HEAD", "POST", "DELETE", "OPTIONS")
                .allowedHeaders(HttpHeaders.CONTENT_TYPE, CSRF_HEADER)
                .allowCredentials(true);
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        var reservationCacheControl = new WebContentInterceptor();
        reservationCacheControl.setCacheControl(CacheControl.noStore().cachePrivate());
        registry.addInterceptor(reservationCacheControl).addPathPatterns("/api/reservations", "/api/reservations/**");
        registry.addInterceptor(new ReservationWriteProtection()).addPathPatterns("/api/reservations", "/api/reservations/**");
    }

    private class ReservationWriteProtection implements HandlerInterceptor {
        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
            if (request.getMethod().equals("POST") || request.getMethod().equals("DELETE")) {
                String origin = request.getHeader(HttpHeaders.ORIGIN);
                // Browsers cannot set this custom header on a cross-origin request without an approved preflight.
                if (!"1".equals(request.getHeader(CSRF_HEADER)) || (origin != null && !frontendOrigin.equals(origin))) {
                    throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Reservation write request rejected.");
                }
            }
            return true;
        }
    }
}
