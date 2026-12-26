package com.gyeol.shop.member;

import java.util.Collection;
import java.util.List;
import lombok.Getter;
import org.springframework.security.core.CredentialsContainer;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

/** 세션에 저장되는 로그인 사용자. 엔티티 대신 필요한 값만 담습니다. */
@Getter
public class LoginMember implements UserDetails, CredentialsContainer {

    private final Long id;
    private final String username;
    private final String name;
    private final Role role;
    private String password;

    public LoginMember(Member member) {
        this.id = member.getId();
        this.username = member.getEmail();
        this.name = member.getName();
        this.role = member.getRole();
        this.password = member.getPasswordHash();
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        return List.of(new SimpleGrantedAuthority("ROLE_" + role));
    }

    @Override
    public void eraseCredentials() {
        this.password = null;
    }
}
