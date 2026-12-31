package com.civicfix.media.api;

import com.civicfix.media.domain.ImageService;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Approved photos only. Responses are not cached, so taking an approval back works at once. */
@RestController
@RequestMapping("/api/v1/public/photos")
class PublicPhotoController {

    private final ImageService images;

    PublicPhotoController(ImageService images) {
        this.images = images;
    }

    @GetMapping("/{id}")
    ResponseEntity<byte[]> photo(@PathVariable long id) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_JPEG).body(images.loadPublic(id));
    }
}
