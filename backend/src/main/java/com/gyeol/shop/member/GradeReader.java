package com.gyeol.shop.member;

/** 회원 등급은 주문 내역으로 계산하므로 등급 모듈이 구현합니다. 주문이 쓰는 모듈은 등급 모듈 대신 이것을 써야 순환하지 않습니다. */
public interface GradeReader {

    MemberGrade gradeOf(Long memberId);
}
