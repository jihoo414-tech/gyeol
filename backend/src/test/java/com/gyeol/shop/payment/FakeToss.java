package com.gyeol.shop.payment;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Queue;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import tools.jackson.databind.json.JsonMapper;

/**
 * 토스페이먼츠의 승인, 조회, 취소 API를 공식 문서에 적힌 대로 흉내 냅니다. 실제 테스트 환경에서는 만들기 어려운
 * "처리는 됐는데 응답이 끊긴 경우"를 만들 수 있습니다.
 */
class FakeToss {

    /** 다음 요청 하나에 일어날 일 */
    enum Fault {
        /** 처리하고 나서 응답을 보내지 않고 연결을 끊음 */
        DROP_AFTER,
        /** 처리하지 않고 500으로 답함 */
        ERROR_BEFORE,
        /** 카드사가 거절함 */
        REJECT,
        /** 시크릿 키가 틀림 */
        BAD_KEY
    }

    static class Payment {
        final String orderUid;
        final long amount;
        volatile String status = "IN_PROGRESS";
        volatile long canceled;

        Payment(String orderUid, long amount) {
            this.orderUid = orderUid;
            this.amount = amount;
        }
    }

    private record Answer(int status, String body) {
    }

    private static final JsonMapper JSON = JsonMapper.builder().build();

    final Queue<Fault> confirmFaults = new ConcurrentLinkedQueue<>();
    final Queue<Fault> findFaults = new ConcurrentLinkedQueue<>();
    final Queue<Fault> cancelFaults = new ConcurrentLinkedQueue<>();
    final AtomicInteger confirmCalls = new AtomicInteger();
    private final Map<String, Payment> payments = new ConcurrentHashMap<>();
    private final Map<String, Answer> answers = new ConcurrentHashMap<>();
    private final HttpServer server;

    FakeToss() {
        try {
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/v1/payments", this::handle);
        server.start();
    }

    String url() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** 손님이 결제창에서 카드 인증을 마친 상태. 돈은 아직 빠져나가지 않았습니다. */
    String authenticate(String orderUid, long amount) {
        String paymentKey = "test_" + UUID.randomUUID();
        payments.put(paymentKey, new Payment(orderUid, amount));
        return paymentKey;
    }

    Payment payment(String paymentKey) {
        return payments.get(paymentKey);
    }

    void reset() {
        confirmFaults.clear();
        findFaults.clear();
        cancelFaults.clear();
        confirmCalls.set(0);
    }

    private void handle(HttpExchange exchange) throws IOException {
        try (exchange) {
            String path = exchange.getRequestURI().getPath().substring("/v1/payments/".length());
            var body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
            if (exchange.getRequestMethod().equals("GET")) {
                answer(exchange, findFaults.poll(), () -> found(payments.get(path)));
            } else if (path.equals("confirm")) {
                confirmCalls.incrementAndGet();
                answer(exchange, confirmFaults.poll(), () -> once(exchange, () -> confirm(JSON.readValue(body, Map.class))));
            } else {
                String key = path.replace("/cancel", "");
                answer(exchange, cancelFaults.poll(), () -> once(exchange,
                        () -> cancel(payments.get(key), JSON.readValue(body, Map.class))));
            }
        }
    }

    private void answer(HttpExchange exchange, Fault fault, java.util.function.Supplier<Answer> work) throws IOException {
        if (!"Basic dGVzdF9za19mYWtlOg==".equals(exchange.getRequestHeaders().getFirst("Authorization"))) {
            fault = Fault.BAD_KEY;
        }
        Answer answer = switch (fault) {
            case ERROR_BEFORE -> error(500, "FAILED_PAYMENT_INTERNAL_SYSTEM_PROCESSING", "결제가 완료되지 않았어요.");
            case REJECT -> error(403, "REJECT_CARD_PAYMENT", "한도초과 혹은 잔액부족으로 결제에 실패했습니다.");
            case BAD_KEY -> error(401, "UNAUTHORIZED_KEY", "인증되지 않은 시크릿 키 혹은 클라이언트 키 입니다.");
            case null, default -> work.get();
        };
        if (fault == Fault.DROP_AFTER) {
            return;
        }
        byte[] bytes = answer.body().getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json;charset=UTF-8");
        exchange.sendResponseHeaders(answer.status(), bytes.length);
        exchange.getResponseBody().write(bytes);
    }

    /** 같은 멱등키면 처음 답을 그대로 돌려줍니다. */
    private Answer once(HttpExchange exchange, java.util.function.Supplier<Answer> work) {
        String key = exchange.getRequestURI() + exchange.getRequestHeaders().getFirst("Idempotency-Key");
        return answers.computeIfAbsent(key, k -> work.get());
    }

    private Answer confirm(Map<?, ?> request) {
        Payment payment = payments.get(String.valueOf(request.get("paymentKey")));
        if (payment == null) {
            return error(404, "NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다.");
        }
        if (!payment.status.equals("IN_PROGRESS")) {
            return error(400, "ALREADY_PROCESSED_PAYMENT", "이미 처리된 결제 입니다.");
        }
        if (!payment.orderUid.equals(request.get("orderId")) || payment.amount != ((Number) request.get("amount")).longValue()) {
            return error(400, "INVALID_REQUEST", "잘못된 요청입니다.");
        }
        payment.status = "DONE";
        return found(payment);
    }

    private Answer cancel(Payment payment, Map<?, ?> request) {
        long amount = ((Number) request.get("cancelAmount")).longValue();
        if (payment.canceled + amount > payment.amount) {
            return error(403, "NOT_CANCELABLE_AMOUNT", "취소 할 수 없는 금액 입니다.");
        }
        payment.canceled += amount;
        payment.status = payment.canceled == payment.amount ? "CANCELED" : "PARTIAL_CANCELED";
        return found(payment);
    }

    private static Answer found(Payment payment) {
        if (payment == null) {
            return error(404, "NOT_FOUND_PAYMENT", "존재하지 않는 결제 정보 입니다.");
        }
        return new Answer(200, JSON.writeValueAsString(Map.of("orderId", payment.orderUid, "status", payment.status,
                "totalAmount", payment.amount, "balanceAmount", payment.amount - payment.canceled, "method", "카드",
                "version", "2022-11-16")));
    }

    private static Answer error(int status, String code, String message) {
        return new Answer(status, JSON.writeValueAsString(Map.of("code", code, "message", message)));
    }
}
