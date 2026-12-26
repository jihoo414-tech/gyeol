package com.gyeol.shop.order;

import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface OrderReturnRepository extends JpaRepository<OrderReturn, Long> {

    @Query("select r.orderItem.order.id from OrderReturn r where r.id = :id")
    Optional<Long> findOrderId(Long id);

    @EntityGraph(attributePaths = "orderItem.order")
    @Query("select r from OrderReturn r where :status is null or r.status = :status")
    Page<OrderReturn> findAllByStatus(ReturnStatus status, Pageable pageable);
}
