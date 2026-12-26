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

    /** 이미 본 브라우저에도 지운 사진이 오래 남지 않게 한 시간만 보관합니다. next.config.ts의 minimumCacheTTL과 같습니다. */
    @GetMapping("/{id}")
    public ResponseEntity<byte[]> get(@PathVariable String id) {
        Image image = imageRepository.findById(id)
                .orElseThrow(() -> ApiException.notFound("사진을 찾을 수 없습니다."));
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(image.getContentType()))
                .cacheControl(CacheControl.maxAge(Duration.ofHours(1)).cachePublic())
                .body(image.getContent());
    }

    /** 사진이 있는지만 확인합니다. 줄인 사진을 보여 줄 때마다 부르므로 사진 내용은 읽지 않습니다. */
    @RequestMapping(path = "/{id}", method = RequestMethod.HEAD)
    public ResponseEntity<Void> exists(@PathVariable String id) {
        return imageRepository.existsById(id) ? ResponseEntity.ok().build() : ResponseEntity.notFound().build();
    }
}
