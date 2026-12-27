package com.gyeol.shop.member;

import java.util.Collection;
import java.util.Map;

/** 회원 등급은 주문 내역으로 계산하므로 등급 모듈이 구현합니다. 주문이 쓰는 모듈은 등급 모듈 대신 이것을 써야 순환하지 않습니다. */
public interface GradeReader {

    MemberGrade gradeOf(Long memberId);

    /** 여러 회원의 등급을 한 번에 구합니다. 받은 번호는 모두 결과에 들어 있습니다. */
    Map<Long, MemberGrade> gradesOf(Collection<Long> memberIds);
}
