package com.gyeol.shop.partner;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.common.PageResponse;
import com.gyeol.shop.member.ManagedBrandReader;
import com.gyeol.shop.product.Brand;
import com.gyeol.shop.product.BrandRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 브랜드 담당자와 초대. 담당자인지는 세션에 담지 않고 요청마다 확인하므로, 해제하면 바로 관리할 수 없게 됩니다.
 * 이메일을 보낼 수 없어서 관리자가 초대 링크를 직접 전달합니다.
 */
@Service
@RequiredArgsConstructor
@Transactional
public class PartnerService implements ManagedBrandReader {

    static final int INVITE_DAYS = 7;
    private static final int PAGE_SIZE = 20;
    private static final SecureRandom RANDOM = new SecureRandom();

    private final JdbcClient jdbcClient;
    private final BrandRepository brandRepository;

    public record Manager(Long memberId, String name, String email) {
    }

    /** inviteExpiresAt은 지금 쓸 수 있는 초대가 없으면 null입니다. */
    public record BrandPartners(Long id, String name, int commissionRate, long productCount, List<Manager> managers,
                                Instant inviteExpiresAt) {
    }

    /** code는 만들 때 한 번만 알 수 있습니다. */
    public record Invite(String code, Instant expiresAt) {
    }

    private record ManagerRow(Long brandId, Long memberId, String name, String email) {
    }

    private record InviteRow(Long brandId, LocalDateTime expiresAt) {
    }

    private record ProductCount(Long brandId, long products) {
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<ManagedBrand> managedBrand(Long memberId) {
        return jdbcClient.sql("""
                        select b.id, b.name from brand_manager m join brand b on b.id = m.brand_id
                        where m.member_id = :memberId""")
                .param("memberId", memberId).query(ManagedBrand.class).optional();
    }

    @Transactional(readOnly = true)
    public ManagedBrand requireBrand(Long memberId) {
        return managedBrand(memberId).orElseThrow(() -> ApiException.forbidden("브랜드 담당자만 쓸 수 있습니다."));
    }

    @Transactional(readOnly = true)
    public PageResponse<BrandPartners> list(String q, int page) {
        if (page < 0) {
            throw ApiException.badRequest("페이지 정보가 올바르지 않습니다.");
        }
        var brands = brandRepository.findByNameContaining(q.strip(), PageRequest.of(page, PAGE_SIZE, Sort.by("name")));
        // 찾은 브랜드가 없어도 "in ()"이 되지 않게 없는 번호를 하나 넣습니다.
        var ids = Stream.concat(Stream.of(0L), brands.stream().map(Brand::getId)).toList();
        Map<Long, List<Manager>> managers = jdbcClient.sql("""
                        select bm.brand_id, m.id member_id, m.name, m.email
                        from brand_manager bm join member m on m.id = bm.member_id
                        where bm.brand_id in (:ids) order by bm.joined_at, m.id""")
                .param("ids", ids).query(ManagerRow.class).stream()
                .collect(Collectors.groupingBy(ManagerRow::brandId, Collectors.mapping(
                        r -> new Manager(r.memberId(), r.name(), r.email()), Collectors.toList())));
        Map<Long, Instant> invites = jdbcClient.sql("""
                        select brand_id, expires_at from brand_invite
                        where brand_id in (:ids) and expires_at > utc_timestamp(6)""")
                .param("ids", ids).query(InviteRow.class).stream()
                .collect(Collectors.toMap(InviteRow::brandId, r -> r.expiresAt().toInstant(ZoneOffset.UTC)));
        Map<Long, Long> products = jdbcClient.sql("""
                        select brand_id, count(*) products from product where brand_id in (:ids) group by brand_id""")
                .param("ids", ids).query(ProductCount.class).stream()
                .collect(Collectors.toMap(ProductCount::brandId, ProductCount::products));
        return PageResponse.from(brands.map(b -> new BrandPartners(b.getId(), b.getName(), b.getCommissionRate(),
                products.getOrDefault(b.getId(), 0L),
                managers.getOrDefault(b.getId(), List.of()), invites.get(b.getId()))));
    }

    /** 상품이 없는 새 브랜드도 담당자를 먼저 초대할 수 있게 합니다. */
    public Long addBrand(String name) {
        try {
            return brandRepository.saveAndFlush(new Brand(name.strip())).getId();
        } catch (DataIntegrityViolationException e) {
            throw ApiException.conflict("같은 이름의 브랜드가 이미 있습니다.");
        }
    }

    /** 바꾼 뒤의 주문부터 적용됩니다. */
    public void changeCommissionRate(Long brandId, int commissionRate) {
        brandRepository.findById(brandId).orElseThrow(() -> ApiException.notFound("브랜드를 찾을 수 없습니다."))
                .changeCommissionRate(commissionRate);
    }

    /** 다시 만들면 이전 초대 링크는 쓸 수 없습니다. */
    public Invite invite(Long brandId) {
        if (!brandRepository.existsById(brandId)) {
            throw ApiException.notFound("브랜드를 찾을 수 없습니다.");
        }
        byte[] bytes = new byte[32];
        RANDOM.nextBytes(bytes);
        String code = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        jdbcClient.sql("""
                        insert into brand_invite (brand_id, code_hash, expires_at)
                        values (:brandId, :hash, utc_timestamp(6) + interval :days day) as new
                        on duplicate key update code_hash = new.code_hash, expires_at = new.expires_at""")
                .param("brandId", brandId).param("hash", hash(code)).param("days", INVITE_DAYS).update();
        var expiresAt = jdbcClient.sql("select expires_at from brand_invite where brand_id = :brandId")
                .param("brandId", brandId).query(LocalDateTime.class).single();
        return new Invite(code, expiresAt.toInstant(ZoneOffset.UTC));
    }

    @Transactional(readOnly = true)
    public ManagedBrand invitedBrand(String code) {
        return findInvite(code, "");
    }

    /** 초대는 한 번만 쓸 수 있습니다. 두 사람이 동시에 눌러도 한 명만 되도록 초대를 잠급니다. */
    public ManagedBrand accept(Long memberId, String code) {
        ManagedBrand brand = findInvite(code, "for update");
        int added = jdbcClient.sql("""
                        insert ignore into brand_manager (member_id, brand_id, joined_at)
                        values (:memberId, :brandId, utc_timestamp(6))""")
                .param("memberId", memberId).param("brandId", brand.id()).update();
        if (added == 0) {
            throw ApiException.conflict("이미 브랜드를 맡고 있는 계정입니다. 한 계정은 한 브랜드만 맡을 수 있습니다.");
        }
        jdbcClient.sql("delete from brand_invite where brand_id = :brandId").param("brandId", brand.id()).update();
        return brand;
    }

    public void removeManager(Long brandId, Long memberId) {
        int removed = jdbcClient.sql("delete from brand_manager where brand_id = :brandId and member_id = :memberId")
                .param("brandId", brandId).param("memberId", memberId).update();
        if (removed == 0) {
            throw ApiException.notFound("담당자를 찾을 수 없습니다.");
        }
    }

    private ManagedBrand findInvite(String code, String lock) {
        return jdbcClient.sql("""
                        select b.id, b.name from brand_invite i join brand b on b.id = i.brand_id
                        where i.code_hash = :hash and i.expires_at > utc_timestamp(6) %s""".formatted(lock))
                .param("hash", hash(code)).query(ManagedBrand.class).optional()
                .orElseThrow(() -> ApiException.notFound("쓸 수 없는 초대 링크입니다. 이미 썼거나 기한이 지났을 수 있습니다."));
    }

    private static String hash(String code) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(code.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
