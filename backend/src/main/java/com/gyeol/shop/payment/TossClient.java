package com.gyeol.shop.payment;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import io.micrometer.observation.ObservationRegistry;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * 토스페이먼츠 결제 API. 실패를 "확실히 처리되지 않음"(Rejected)과 "처리됐는지 모름"(Unclear)으로 나눕니다.
 * 모르는 것을 실패로 여기면 돈은 빠져나갔는데 주문이 없는 일이 생기므로, 확실하지 않으면 모두 Unclear로 봅니다.
 */
@Slf4j
@Component
class TossClient {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(3);
    static final Duration READ_TIMEOUT = Duration.ofSeconds(10);

    /** 4xx로 오지만 이미 처리됐거나 처리하는 중이거나 잠깐의 오류일 수 있는 것 */
    private static final Set<String> UNCLEAR_CODES = Set.of("ALREADY_PROCESSED_PAYMENT", "ALREADY_CANCELED_PAYMENT",
            "PROVIDER_ERROR", "IDEMPOTENT_REQUEST_PROCESSING", "FORBIDDEN_CONSECUTIVE_REQUEST");
    /** 키 설정이 잘못된 것. 손님이 고칠 수 없습니다. */
    private static final Set<String> KEY_CODES = Set.of("UNAUTHORIZED_KEY", "INVALID_API_KEY",
            "INCORRECT_BASIC_AUTH_FORMAT", "FORBIDDEN_REQUEST");

    private final RestClient client;

    sealed interface Result {
    }

    /** 결제 정보. canceledAmount는 지금까지 취소(환불)한 금액입니다. */
    record Found(String orderUid, TossStatus status, long totalAmount, long canceledAmount, String method)
            implements Result {
    }

    /** keyProblem이면 결제가 아니라 서버의 키 설정이 잘못된 것입니다. */
    record Rejected(String code, String message, boolean keyProblem) implements Result {
        String describe() {
            return code + ": " + message;
        }
    }

    record Unclear(String reason) implements Result {
    }

    enum TossStatus { READY, IN_PROGRESS, WAITING_FOR_DEPOSIT, DONE, CANCELED, PARTIAL_CANCELED, ABORTED, EXPIRED }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record PaymentBody(String orderId, TossStatus status, Long totalAmount, Long balanceAmount, String method) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record ErrorBody(String code, String message) {
    }

    TossClient(TossSettings settings, ObservationRegistry observations,
               @Value("${app.payment.toss.api-url}") String apiUrl) {
        var factory = new JdkClientHttpRequestFactory(HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build());
        factory.setReadTimeout(READ_TIMEOUT);
        client = RestClient.builder().baseUrl(apiUrl).requestFactory(factory).observationRegistry(observations)
                .defaultHeaders(headers -> headers.setBasicAuth(settings.secretKey, "")).build();
    }

    /** 같은 주문 번호로 여러 번 불러도 토스는 한 번만 승인하고 같은 답을 줍니다. */
    Result confirm(String paymentKey, String orderUid, long amount) {
        return send(client.post().uri("/v1/payments/confirm").header("Idempotency-Key", orderUid)
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("paymentKey", paymentKey, "orderId", orderUid, "amount", amount)));
    }

    Result find(String paymentKey) {
        return send(client.get().uri("/v1/payments/{paymentKey}", paymentKey));
    }

    Result cancel(String paymentKey, long amount, String reason, String idempotencyKey) {
        return send(client.post().uri("/v1/payments/{paymentKey}/cancel", paymentKey)
                .header("Idempotency-Key", idempotencyKey).contentType(MediaType.APPLICATION_JSON)
                .body(Map.of("cancelReason", reason, "cancelAmount", amount)));
    }

    private static Result send(RestClient.RequestHeadersSpec<?> request) {
        try {
            var body = request.retrieve().body(PaymentBody.class);
            if (body == null || body.status() == null || body.totalAmount() == null || body.balanceAmount() == null) {
                return new Unclear("토스페이먼츠의 답을 읽을 수 없습니다.");
            }
            return new Found(body.orderId(), body.status(), body.totalAmount(),
                    body.totalAmount() - body.balanceAmount(), body.method());
        } catch (RestClientResponseException e) {
            return classify(e);
        } catch (RestClientException e) {
            // 시간 초과나 끊긴 연결. 요청이 토스에 도착해 처리됐을 수 있습니다.
            return new Unclear(e.getMostSpecificCause().getClass().getSimpleName());
        }
    }

    private static Result classify(RestClientResponseException e) {
        ErrorBody error = null;
        try {
            error = e.getResponseBodyAs(ErrorBody.class);
        } catch (RuntimeException unreadable) {
            log.debug("토스페이먼츠의 오류 본문이 JSON이 아닙니다.", unreadable);
        }
        HttpStatusCode status = e.getStatusCode();
        // 오류 코드가 없으면 토스가 아니라 중간의 프록시가 답했을 수 있습니다.
        if (error == null || error.code() == null) {
            return new Unclear("HTTP " + status.value());
        }
        if (KEY_CODES.contains(error.code())) {
            log.error("토스페이먼츠 키 설정을 확인하세요: {}", error.code());
            return new Rejected(error.code(), error.message(), true);
        }
        if (!status.is4xxClientError() || status.value() == 408 || status.value() == 409 || status.value() == 429
                || UNCLEAR_CODES.contains(error.code())) {
            return new Unclear(error.code());
        }
        return new Rejected(error.code(), error.message(), false);
    }
}
