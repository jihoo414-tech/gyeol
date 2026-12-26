package com.gyeol.shop.image;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import lombok.*;

/**
 * 올린 사진 파일. 쓰는 쪽(상품 등)은 이 엔티티 대신 id만 저장합니다.
 * 연관으로 묶으면 목록을 읽을 때 사진 내용까지 함께 읽을 수 있습니다.
 */
@Entity
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Image {

    /** 주소로 쓰이므로 순서를 짐작할 수 없는 값을 씁니다. */
    @Id
    @Column(columnDefinition = "char(36)")
    private String id;

    @Column(nullable = false, columnDefinition = "mediumblob")
    private byte[] content;

    @Column(nullable = false, length = 20)
    private String contentType;

    @Column(nullable = false)
    private Instant createdAt;

    Image(byte[] content, String contentType) {
        this.id = UUID.randomUUID().toString();
        this.content = content;
        this.contentType = contentType;
        this.createdAt = Instant.now();
    }
}
