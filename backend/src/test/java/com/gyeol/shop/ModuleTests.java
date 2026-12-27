package com.gyeol.shop;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

/** com.gyeol.shop 바로 아래 패키지를 모듈로 보고 경계를 검사합니다. JPQL 문자열 안의 참조는 찾지 못합니다. */
class ModuleTests {

    @Test
    void 모듈끼리_순환하거나_다른_모듈의_내부를_쓰지_않는다() {
        ApplicationModules.of(BackendApplication.class).verify();
    }
}
