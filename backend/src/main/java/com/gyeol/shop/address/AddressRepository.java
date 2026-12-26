package com.gyeol.shop.address;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AddressRepository extends JpaRepository<Address, Long> {

    /** 기본 배송지가 맨 앞이고 나머지는 최근에 추가한 순서입니다. */
    List<Address> findByMemberIdOrderByDefaultAddressDescIdDesc(Long memberId);
}
