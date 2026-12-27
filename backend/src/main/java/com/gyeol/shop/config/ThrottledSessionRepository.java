package com.gyeol.shop.config;

import java.time.Duration;
import java.time.Instant;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.session.Session;
import org.springframework.session.SessionRepository;

/**
 * 마지막 접속 시각을 몇 분에 한 번만 저장합니다. 원래는 조회만 하는 요청도 매번 이 시각을 DB에 씁니다.
 * 저장을 건너뛴 만큼, 마지막 요청 뒤 로그인이 유지되는 시간이 최대 INTERVAL만큼 짧아질 수 있습니다.
 */
@RequiredArgsConstructor
class ThrottledSessionRepository<S extends Session> implements SessionRepository<ThrottledSessionRepository.Throttled<S>> {

    static final Duration INTERVAL = Duration.ofMinutes(5);

    private final SessionRepository<S> delegate;

    @Override
    public Throttled<S> createSession() {
        return new Throttled<>(delegate.createSession());
    }

    /** 바뀐 것이 없는 세션은 delegate가 DB에 쓰지 않습니다. */
    @Override
    public void save(Throttled<S> session) {
        delegate.save(session.origin);
    }

    @Override
    public Throttled<S> findById(String id) {
        S session = delegate.findById(id);
        return session == null ? null : new Throttled<>(session);
    }

    @Override
    public void deleteById(String id) {
        delegate.deleteById(id);
    }

    @RequiredArgsConstructor
    static class Throttled<S extends Session> implements Session {

        private final S origin;

        @Override
        public void setLastAccessedTime(Instant lastAccessedTime) {
            if (!lastAccessedTime.isBefore(origin.getLastAccessedTime().plus(INTERVAL))) {
                origin.setLastAccessedTime(lastAccessedTime);
            }
        }

        @Override
        public Instant getLastAccessedTime() {
            return origin.getLastAccessedTime();
        }

        @Override
        public String getId() {
            return origin.getId();
        }

        @Override
        public String changeSessionId() {
            return origin.changeSessionId();
        }

        @Override
        public <T> T getAttribute(String name) {
            return origin.getAttribute(name);
        }

        @Override
        public Set<String> getAttributeNames() {
            return origin.getAttributeNames();
        }

        @Override
        public void setAttribute(String name, Object value) {
            origin.setAttribute(name, value);
        }

        @Override
        public void removeAttribute(String name) {
            origin.removeAttribute(name);
        }

        @Override
        public Instant getCreationTime() {
            return origin.getCreationTime();
        }

        @Override
        public void setMaxInactiveInterval(Duration interval) {
            origin.setMaxInactiveInterval(interval);
        }

        @Override
        public Duration getMaxInactiveInterval() {
            return origin.getMaxInactiveInterval();
        }

        @Override
        public boolean isExpired() {
            return origin.isExpired();
        }
    }
}
