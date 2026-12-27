package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;

import com.gyeol.shop.order.OrderPlaced;
import io.micrometer.core.instrument.MeterRegistry;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.test.web.server.LocalManagementPort;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Import;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

/** 관리용 포트와 추적 필터는 실제 서버에서만 동작하므로 실제 서버로 요청합니다. */
@Import({TestcontainersConfiguration.class, MonitoringTests.FailingController.class})
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.test.metrics.export=true", "spring.test.tracing.export=true"})
@ExtendWith(OutputCaptureExtension.class)
class MonitoringTests {

    @LocalServerPort int port;
    @LocalManagementPort int managementPort;
    @Autowired ApplicationEventPublisher events;
    @Autowired TransactionTemplate transaction;
    @Autowired MeterRegistry registry;

    /** 로그인 없이 부를 수 있는 주소 아래에 일부러 실패하는 요청을 둡니다. */
    @TestConfiguration(proxyBeanMethods = false)
    @RestController
    static class FailingController {
        @GetMapping("/api/products/test/broken")
        void broken() {
            throw new IllegalStateException("일부러 낸 오류");
        }

        @GetMapping("/api/products/test/locked")
        void locked() {
            throw new CannotAcquireLockException("일부러 낸 잠금 충돌");
        }
    }

    @Test
    void 관리용_포트에서만_상태와_지표를_볼_수_있다() throws Exception {
        assertThat(get(managementPort, "/actuator/health/readiness").body()).isEqualTo("{\"status\":\"UP\"}");
        assertThat(get(managementPort, "/actuator/health/liveness").statusCode()).isEqualTo(200);
        assertThat(get(managementPort, "/actuator/env").statusCode()).isEqualTo(401);
        assertThat(get(port, "/actuator/prometheus").statusCode()).isEqualTo(401);
        assertThat(get(port, "/actuator/health").statusCode()).isEqualTo(401);
    }

    @Test
    void 대시보드와_경보가_쓰는_지표를_내보낸다() throws Exception {
        assertThat(get(port, "/api/products").statusCode()).isEqualTo(200);

        assertThat(metrics()).contains("http_server_requests_seconds_bucket{", "le=\"1.0\"", "uri=\"/api/products\"",
                "gyeol_orders_paid_won_count", "gyeol_orders_paid_won_sum", "gyeol_payment_oldest_confirming_seconds", "gyeol_payment_refunds{status=\"failed\"}",
                "hikaricp_connections_pending",
                "hikaricp_connections_active", "hikaricp_connections_max", "jvm_memory_usage_after_gc",
                "jvm_memory_used_bytes{area=\"heap\"", "process_cpu_usage");
    }

    @Test
    void 잠금_충돌은_다른_409와_구분된다() throws Exception {
        assertThat(get(port, "/api/products/test/locked").statusCode()).isEqualTo(409);
        assertThat(metrics()).containsPattern(
                "http_server_requests_seconds_count\\{.*exception=\"CannotAcquireLockException\".*status=\"409\"");
    }

    @Test
    void 처리하지_못한_오류는_응답과_같은_추적_번호로_한_번만_남는다(CapturedOutput output) throws Exception {
        var response = get(port, "/api/products/test/broken");
        assertThat(response.statusCode()).isEqualTo(500);
        assertThat(response.body()).doesNotContain("일부러 낸 오류");
        String traceId = response.headers().firstValue("X-Trace-Id").orElseThrow();
        assertThat(output.getAll().lines().filter(line -> line.contains(" ERROR ")))
                .singleElement().asString().contains(traceId, "GET /api/products/test/broken");
    }

    @Test
    void 저장된_주문만_센다() {
        var paid = registry.get("gyeol.orders.paid").summary();
        transaction.executeWithoutResult(status -> {
            events.publishEvent(new OrderPlaced(1L, 5000));
            status.setRollbackOnly();
        });
        assertThat(paid.count()).isZero();

        transaction.executeWithoutResult(status -> events.publishEvent(new OrderPlaced(2L, 30000)));
        assertThat(paid.count()).isEqualTo(1);
        assertThat(paid.totalAmount()).isEqualTo(30000);
    }

    private String metrics() throws Exception {
        return get(managementPort, "/actuator/prometheus").body();
    }

    private static HttpResponse<String> get(int port, String path) throws Exception {
        try (var client = HttpClient.newHttpClient()) {
            return client.send(HttpRequest.newBuilder(URI.create("http://localhost:" + port + path)).build(),
                    BodyHandlers.ofString());
        }
    }
}
