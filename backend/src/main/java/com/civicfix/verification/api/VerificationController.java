package com.civicfix.verification.api;

import com.civicfix.common.security.CurrentUser;
import com.civicfix.common.validation.TextLength;
import com.civicfix.common.web.Uploads;
import com.civicfix.verification.domain.FixToJudge;
import com.civicfix.verification.domain.VerificationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/issues/{id}/verification")
class VerificationController {

    /** The round is the attempt the citizen was looking at, so an old screen cannot judge a new repair. */
    record AnswerRequest(
            @NotNull Integer round,
            @NotNull(message = "Say whether it is fixed.") Boolean confirmed,
            @TextLength(min = 0, max = 500, message = "Use at most 500 characters.") String comment,
            @Size(max = 3, message = "Add 1 to 3 photos.") List<MultipartFile> photos) {}

    private final VerificationService verifications;

    VerificationController(VerificationService verifications) {
        this.verifications = verifications;
    }

    @GetMapping
    FixToJudge fix(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return verifications.fixToJudge(CurrentUser.id(jwt), id);
    }

    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void answer(@PathVariable long id, @Valid @ModelAttribute AnswerRequest r, @AuthenticationPrincipal Jwt jwt) {
        if (r.confirmed()) {
            verifications.confirm(CurrentUser.id(jwt), id, r.round());
        } else {
            String comment = r.comment() == null || r.comment().isBlank() ? null : r.comment().strip();
            verifications.dispute(CurrentUser.id(jwt), id, r.round(), comment,
                    r.photos() == null ? List.of() : Uploads.bytes(r.photos()));
        }
    }
}
