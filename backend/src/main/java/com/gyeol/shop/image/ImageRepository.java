package com.gyeol.shop.image;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ImageRepository extends JpaRepository<Image, String> {

    /** 사진 내용을 읽지 않고 바로 지웁니다. */
    @Modifying
    @Query("delete from Image i where i.id = :id")
    void deleteDirectly(String id);
}
