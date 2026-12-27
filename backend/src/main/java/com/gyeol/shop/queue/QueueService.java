package com.gyeol.shop.queue;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.product.ProductOptionRepository;
import com.gyeol.shop.product.ProductRepository;
import com.gyeol.shop.queue.QueueStore.Place;
import io.micrometer.core.instrument.Gauge;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Duration;
import java.time.Instant;
import java.util.Collection;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataAccessException;
import org.springframework.stereotype.Service;

/**
 * 한정 발매 상품을 한꺼번에 사려는 회원을 줄 세워 정원만큼만 구매로 들여보냅니다.
 * 재고와 구매 제한은 여전히 OrderService가 DB 잠금으로 지킵니다. 그래서 Redis가 꺼지면 줄을 세우지 않고 판매를 계속합니다.
 */
@Slf4j
@Service
public class QueueService {

    private final QueueStore store;
    private final QueueProperties properties;
    private final ProductRepository productRepository;
    private final ProductOptionRepository optionRepository;
    private final AtomicBoolean down = new AtomicBoolean();
    /** 기다리는 회원이 순서를 확인할 때마다 DB를 읽지 않게 품절 여부를 1초 동안 기억합니다. 주문할 때의 재고 확인과는 상관없습니다. */
    private final LoadingCache<Long, Boolean> soldOut;

    public enum Status { WAITING, ADMITTED, SOLD_OUT }

    /**
     * ticket은 순서를 확인할 때 쓰는 대기표, pollAfterMs는 다음에 확인할 때까지 기다릴 시간입니다.
     * 줄을 세우지 않는 상품이면 ticket과 expiresAt이 null인 ADMITTED입니다.
     */
    public record QueueResponse(Status status, String ticket, long ahead, Instant expiresAt, int pollAfterMs) {

        private static final QueueResponse OPEN = new QueueResponse(Status.ADMITTED, null, 0, null, 0);
        private static final QueueResponse SOLD_OUT = new QueueResponse(Status.SOLD_OUT, null, 0, null, 0);

        static QueueResponse from(Place place, String ticket) {
            return place.admitted() ? new QueueResponse(Status.ADMITTED, ticket, 0, place.expiresAt(), 0)
                    : new QueueResponse(Status.WAITING, ticket, place.ahead(), null, pollAfterMs(place.ahead()));
        }

        /** 앞에 사람이 많을수록 드물게 확인하게 해 요청 수를 줄입니다. */
        private static int pollAfterMs(long ahead) {
            return ahead < 100 ? 1000 : ahead < 1000 ? 3000 : 5000;
        }
    }

    QueueService(QueueStore store, QueueProperties properties, ProductRepository productRepository,
                 ProductOptionRepository optionRepository, MeterRegistry registry) {
        this.store = store;
        this.properties = properties;
        this.productRepository = productRepository;
        this.optionRepository = optionRepository;
        this.soldOut = Caffeine.newBuilder().expireAfterWrite(Duration.ofSeconds(1)).maximumSize(1000)
                .build(id -> !optionRepository.existsInStock(id));
        Gauge.builder("gyeol.queue.down", () -> down.get() ? 1 : 0)
                .description("Redis에 연결하지 못해 대기열 없이 판매하는 중이면 1").register(registry);
    }

    public QueueResponse join(Long memberId, Long productId) {
        var release = productRepository.findReleaseOnSale(productId)
                .orElseThrow(() -> ApiException.notFound("상품을 찾을 수 없습니다."));
        if (release.getOpensAt() == null || !properties.enabled()) {
            return QueueResponse.OPEN;
        }
        if (Instant.now().isBefore(release.getOpensAt())) {
            throw ApiException.conflict("아직 판매를 시작하지 않은 상품입니다.");
        }
        if (soldOut.get(productId)) {
            return QueueResponse.SOLD_OUT;
        }
        String ticket = UUID.randomUUID().toString();
        return orWhenDown(() -> QueueResponse.from(store.join(productId, memberId, ticket), ticket), QueueResponse.OPEN);
    }

    public QueueResponse check(Long productId, String ticket) {
        var response = orWhenDown(() -> {
            Place place = store.check(productId, ticket);
            if (place == null) {
                throw ApiException.notFound("자리를 비운 동안 순서가 지났습니다. 다시 줄을 서 주세요.");
            }
            return QueueResponse.from(place, ticket);
        }, QueueResponse.OPEN);
        // 없는 상품 번호로 DB를 조회하지 않도록 대기표가 맞을 때만 봅니다. 이미 입장한 회원은 주문까지 하게 둡니다.
        return response.status() == Status.WAITING && soldOut.get(productId) ? QueueResponse.SOLD_OUT : response;
    }

    /** 주문을 마치거나 그만두면 자리를 비웁니다. 비우지 못해도 시간이 지나면 저절로 빕니다. */
    public void leave(Long memberId, Collection<Long> productIds) {
        if (properties.enabled()) {
            productIds.forEach(id -> orWhenDown(() -> {
                store.leave(id, memberId);
                return null;
            }, null));
        }
    }

    public void requirePassForOption(Long memberId, Long optionId) {
        if (properties.enabled()) {
            requirePass(memberId, optionRepository.findOpenedLimitedProductId(optionId, Instant.now())
                    .map(Set::of).orElse(Set.of()));
        }
    }

    /** productIds는 한정 발매 상품의 번호입니다. */
    public void requirePass(Long memberId, Collection<Long> productIds) {
        if (properties.enabled()
                && !productIds.stream().allMatch(id -> orWhenDown(() -> store.hasPass(id, memberId), true))) {
            throw ApiException.conflict("아직 순서가 되지 않았거나 구매 시간이 지났습니다. 다시 눌러 줄을 서 주세요.");
        }
    }

    /** Redis에 연결하지 못하면 whenDown을 씁니다. 요청마다 남기지 않고 상태가 바뀔 때만 기록합니다. */
    private <T> T orWhenDown(Supplier<T> action, T whenDown) {
        try {
            T result = action.get();
            if (down.compareAndSet(true, false)) {
                log.info("Redis에 다시 연결되어 한정 발매 대기열을 켭니다.");
            }
            return result;
        } catch (DataAccessException e) {
            if (down.compareAndSet(false, true)) {
                log.warn("Redis에 연결하지 못해 한정 발매 대기열 없이 판매합니다. {}", e.getMostSpecificCause().toString());
            }
            return whenDown;
        }
    }
}
