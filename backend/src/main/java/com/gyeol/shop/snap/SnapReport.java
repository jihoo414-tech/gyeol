package com.gyeol.shop.snap;

import com.gyeol.shop.member.Member;
import jakarta.persistence.*;
import java.time.Instant;
import lombok.*;

/** 한 회원이 스냅마다 한 번 신고할 수 있습니다. */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
@Table(uniqueConstraints = @UniqueConstraint(columnNames = {"snap_id", "member_id"}))
public class SnapReport {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "snap_id")
    private Snap snap;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "member_id")
    private Member member;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ReportReason reason;

    @Column(nullable = false)
    private Instant createdAt;

    /** 관리자가 확인한 시각. 아직이면 null입니다. */
    private Instant handledAt;

    public SnapReport(Snap snap, Member member, ReportReason reason) {
        this.snap = snap;
        this.member = member;
        this.reason = reason;
        this.createdAt = Instant.now();
    }
}
