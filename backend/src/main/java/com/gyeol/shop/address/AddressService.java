package com.gyeol.shop.address;

import com.gyeol.shop.common.ApiException;
import com.gyeol.shop.member.Member;
import com.gyeol.shop.member.MemberRepository;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** 기본 배송지가 늘 하나이도록, 바꾸는 작업은 모두 회원 행을 먼저 잠그고 한 번에 하나씩 처리합니다. */
@Service
@RequiredArgsConstructor
@Transactional
public class AddressService {

    static final int MAX_COUNT = 20;

    private final AddressRepository addressRepository;
    private final MemberRepository memberRepository;

    public record AddressResponse(Long id, String receiverName, String phone, String address, boolean isDefault) {
        static AddressResponse from(Address a) {
            return new AddressResponse(a.getId(), a.getReceiverName(), a.getPhone(), a.getAddress(), a.isDefaultAddress());
        }
    }

    @Transactional(readOnly = true)
    public List<AddressResponse> list(Long memberId) {
        return findAll(memberId).stream().map(AddressResponse::from).toList();
    }

    /** 처음 추가한 배송지가 기본 배송지가 됩니다. */
    public Long add(Long memberId, String receiverName, String phone, String address) {
        Member member = lock(memberId);
        int count = findAll(memberId).size();
        if (count >= MAX_COUNT) {
            throw ApiException.conflict("배송지는 " + MAX_COUNT + "개까지 저장할 수 있습니다. 쓰지 않는 배송지를 삭제해 주세요.");
        }
        return addressRepository.save(new Address(member, receiverName, phone, address, count == 0)).getId();
    }

    public void edit(Long memberId, Long id, String receiverName, String phone, String address) {
        lock(memberId);
        pick(findAll(memberId), id).edit(receiverName, phone, address);
    }

    public void makeDefault(Long memberId, Long id) {
        lock(memberId);
        var addresses = findAll(memberId);
        Address target = pick(addresses, id);
        addresses.forEach(a -> a.setDefaultAddress(a == target));
    }

    /** 기본 배송지를 지우면 남은 것 중 가장 최근에 추가한 배송지가 기본이 됩니다. */
    public void delete(Long memberId, Long id) {
        lock(memberId);
        var addresses = findAll(memberId);
        Address target = pick(addresses, id);
        addressRepository.delete(target);
        if (target.isDefaultAddress()) {
            addresses.stream().filter(a -> a != target).findFirst().ifPresent(a -> a.setDefaultAddress(true));
        }
    }

    private Member lock(Long memberId) {
        return memberRepository.findForUpdate(memberId)
                .orElseThrow(() -> ApiException.notFound("회원을 찾을 수 없습니다."));
    }

    private List<Address> findAll(Long memberId) {
        return addressRepository.findByMemberIdOrderByDefaultAddressDescIdDesc(memberId);
    }

    /** 본인 배송지에서만 찾으므로 남의 배송지는 없는 것으로 봅니다. */
    private static Address pick(List<Address> addresses, Long id) {
        return addresses.stream().filter(a -> a.getId().equals(id)).findFirst()
                .orElseThrow(() -> ApiException.notFound("배송지를 찾을 수 없습니다."));
    }
}
