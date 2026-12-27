package com.gyeol.shop.order;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ShipmentRepository extends JpaRepository<Shipment, Long> {

    @Query("select s.order.id from Shipment s where s.id = :id and s.brand.id = :brandId")
    Optional<Long> findOrderId(Long id, Long brandId);

    long countByOrderId(Long orderId);

    /** status가 null이면 모두 찾습니다. */
    @EntityGraph(attributePaths = "order")
    @Query("select s from Shipment s where s.brand.id = :brandId and (:status is null or s.status = :status)")
    Page<Shipment> findByBrand(Long brandId, OrderStatus status, Pageable pageable);
}
