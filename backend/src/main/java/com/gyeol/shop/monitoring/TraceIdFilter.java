package com.gyeol.shop.monitoring;

import io.micrometer.tracing.Tracer;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

/**
 * 응답 헤더에 추적 번호를 넣어, 실패한 요청 하나를 로그와 추적에서 찾을 수 있게 합니다.
 * 추적을 시작하는 ServerHttpObservationFilter(HIGHEST_PRECEDENCE + 1) 바로 안쪽에서 실행합니다.
 */
@Slf4j
@Component
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
@RequiredArgsConstructor
class TraceIdFilter extends OncePerRequestFilter {

    static final String HEADER = "X-Trace-Id";

    private final Tracer tracer;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        var span = tracer.currentSpan();
        if (span != null) {
            response.setHeader(HEADER, span.context().traceId());
        }
        try {
            chain.doFilter(request, response);
        } catch (ServletException | IOException | RuntimeException e) {
            // Tomcat은 추적이 끝난 뒤에 오류를 남겨 번호가 빠지므로 여기서 남깁니다.
            log.error("요청을 처리하지 못했습니다. {} {}", request.getMethod(), request.getRequestURI(), e);
            throw e;
        }
    }
}
