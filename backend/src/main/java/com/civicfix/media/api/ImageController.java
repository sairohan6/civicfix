package com.civicfix.media.api;

import com.civicfix.common.security.CurrentUser;
import com.civicfix.media.domain.ImageService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/images")
class ImageController {

    private final ImageService images;

    ImageController(ImageService images) {
        this.images = images;
    }

    /** Spring Security adds nosniff and no-store to every response. */
    @GetMapping("/{id}")
    ResponseEntity<byte[]> photo(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return ResponseEntity.ok()
                .contentType(MediaType.IMAGE_JPEG)
                .body(images.load(id, CurrentUser.id(jwt)));
    }
}
