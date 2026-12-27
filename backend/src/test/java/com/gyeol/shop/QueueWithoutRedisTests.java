package com.gyeol.shop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

import com.gyeol.shop.product.AdminProductService;
import com.gyeol.shop.product.AdminProductService.NewOption;
import com.gyeol.shop.product.AdminProductService.ProductForm;
import com.gyeol.shop.product.LimitedRelease;
import com.gyeol.shop.product.SubCategory;
import com.gyeol.shop.queue.QueueService;
import com.gyeol.shop.queue.QueueService.Status;
import io.micrometer.core.instrument.MeterRegistry;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.mysql.MySQLContainer;

/** Redis가 없어도 서버가 켜지고, 대기열 없이 판매를 계속하는지 확인합니다. */
@SpringBootTest(properties = {"spring.data.redis.host=localhost", "spring.data.redis.port=1"})
class QueueWithoutRedisTests {

    @TestConfiguration(proxyBeanMethods = false)
    static class MySqlOnly {
        @Bean
        @ServiceConnection
        MySQLContainer mysqlContainer() {
            return new MySQLContainer("mysql:9.7");
        }
    }

    @Autowired AdminProductService productService;
    @Autowired QueueService queueService;
    @Autowired MeterRegistry registry;

    @Test
    void Redis에_연결하지_못하면_바로_입장시킨다() {
        Long id = productService.create(new ProductForm("소금창고", "대기열 없는 발매", SubCategory.TSHIRT, "설명",
                10000, 0, "#000000"), List.of(new NewOption("M", 3)), new LimitedRelease(Instant.now(), 1));

        assertThat(queueService.join(1L, id).status()).isEqualTo(Status.ADMITTED);
        assertThatCode(() -> queueService.requirePass(1L, List.of(id))).doesNotThrowAnyException();
        assertThatCode(() -> queueService.leave(1L, List.of(id))).doesNotThrowAnyException();
        assertThat(registry.get("gyeol.queue.down").gauge().value()).isEqualTo(1);
    }
}
