package com.gyeol.shop.image;

import com.gyeol.shop.common.ApiException;
import java.time.Duration;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/images")
@RequiredArgsConstructor
public class ImageController {

    private final ImageRepository imageRepository;

    /** 저장한 사진은 바뀌지 않으므로 브라우저가 오래 보관하게 합니다. */
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> get(@PathVariable String id) {
        Image image = imageRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("사진을 찾을 수 없습니다."));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable())
                .body(image.getContent());
    }
}
