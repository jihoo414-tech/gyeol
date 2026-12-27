package com.gyeol.shop.queue;

import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** Redis에 저장하는 상품별 줄. 순서와 입장은 Redis 안에서 한 번에 정해지므로 서버가 여러 대여도 같습니다. */
@Component
@RequiredArgsConstructor
class QueueStore {

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> ENTER =
            RedisScript.of(new ClassPathResource("redis/enter-queue.lua"), List.class);
    private static final RedisScript<Boolean> HAS_PASS =
            RedisScript.of(new ClassPathResource("redis/has-pass.lua"), Boolean.class);

    private final StringRedisTemplate redis;
    private final QueueProperties properties;

    /** ahead는 기다릴 때 앞에 있는 회원 수, expiresAt은 입장했을 때 입장이 끝나는 시각입니다. */
    record Place(boolean admitted, long ahead, Instant expiresAt) {
    }

    /** 줄을 섭니다. 이미 줄에 있거나 입장했으면 그 자리를 그대로 돌려주고 ticket으로도 확인할 수 있게 합니다. */
    Place join(Long productId, Long memberId, String ticket) {
        return enter(productId, memberId.toString(), ticket);
    }

    /** 줄에 없으면 null입니다. */
    Place check(Long productId, String ticket) {
        return enter(productId, "", ticket);
    }

    private Place enter(Long productId, String member, String ticket) {
        var keys = List.of(key(productId, "waiting"), key(productId, "active"), key(productId, "seen"),
                key(productId, "next"), key(productId, "ticket:" + ticket));
        List<?> result = redis.execute(ENTER, keys, member, String.valueOf(properties.capacity()),
                String.valueOf(properties.passTime().toMillis()), String.valueOf(properties.goneAfter().toMillis()));
        long value = (Long) result.get(1);
        return switch (((Long) result.get(0)).intValue()) {
            case 0 -> new Place(false, value, null);
            case 1 -> new Place(true, 0, Instant.ofEpochMilli(value));
            default -> null;
        };
    }

    boolean hasPass(Long productId, Long memberId) {
        return redis.execute(HAS_PASS, List.of(key(productId, "active")), memberId.toString());
    }

    void leave(Long productId, Long memberId) {
        for (String name : List.of("waiting", "active", "seen")) {
            redis.opsForZSet().remove(key(productId, name), memberId.toString());
        }
    }

    /** 중괄호 안이 같으면 Redis Cluster에서도 같은 서버에 저장되어 스크립트가 함께 다룰 수 있습니다. */
    private static String key(Long productId, String name) {
        return "queue:{" + productId + "}:" + name;
    }
}
