package com.gyeol.shop.image;

import com.gyeol.shop.common.ApiException;
import jakarta.persistence.EntityManager;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class ImageService {

    private final ImageRepository imageRepository;
    private final EntityManager entityManager;

    /** 사진을 저장하고 id를 돌려줍니다. 크기 제한은 application.yml의 multipart 설정을 따릅니다. */
    @Transactional
    public String save(MultipartFile file) {
        byte[] content;
        try {
            content = file.getBytes();
        } catch (IOException e) {
            throw ApiException.badRequest("사진을 읽지 못했습니다. 다시 시도해 주세요.");
        }
        Image image = new Image(content, detectType(content));
        // id를 직접 정하므로 save()를 쓰면 먼저 조회합니다. 새 행이 분명하니 바로 저장합니다.
        entityManager.persist(image);
        return image.getId();
    }

    @Transactional
    public void delete(String id) {
        imageRepository.deleteDirectly(id);
    }

    /** 브라우저가 보낸 형식은 믿지 않고 파일 앞부분을 보고 정합니다. */
    private static String detectType(byte[] content) {
        if (startsWith(content, 0, 0xFF, 0xD8, 0xFF)) {
            return "image/jpeg";
        }
        if (startsWith(content, 0, 0x89, 'P', 'N', 'G', '\r', '\n', 0x1A, '\n')) {
            return "image/png";
        }
        if (startsWith(content, 0, 'R', 'I', 'F', 'F') && startsWith(content, 8, 'W', 'E', 'B', 'P')) {
            return "image/webp";
        }
        throw ApiException.badRequest("JPG, PNG, WebP 사진만 올릴 수 있습니다.");
    }

    private static boolean startsWith(byte[] content, int offset, int... signature) {
        if (content.length < offset + signature.length) {
            return false;
        }
        for (int i = 0; i < signature.length; i++) {
            if ((content[offset + i] & 0xFF) != signature[i]) {
                return false;
            }
        }
        return true;
    }
}
