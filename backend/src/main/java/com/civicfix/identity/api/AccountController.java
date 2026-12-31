package com.civicfix.identity.api;

import com.civicfix.common.security.CurrentUser;
import com.civicfix.identity.domain.AuthService;
import com.civicfix.identity.domain.UserService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** What people change about their own account. */
@RestController
@RequestMapping("/api/v1/account")
class AccountController {

    record NameRequest(
            @NotBlank(message = "Enter your name.") @Size(max = 100, message = "Use at most 100 characters.")
            String fullName) {}

    record PasswordRequest(
            @NotBlank(message = "Enter your current password.") String currentPassword,
            @NotNull(message = "Choose a new password.") @Size(min = 8, message = "Use at least 8 characters.")
            @MaxBytes(value = 72, message = "This password is too long. Use at most 72 characters.")
            String newPassword) {

        @Override
        public String toString() {
            return "PasswordRequest[redacted]";
        }
    }

    private final UserService users;
    private final AuthService auth;
    private final RefreshCookie cookie;

    AccountController(UserService users, AuthService auth, RefreshCookie cookie) {
        this.users = users;
        this.auth = auth;
        this.cookie = cookie;
    }

    @PostMapping("/name")
    UserResponse rename(@Valid @RequestBody NameRequest request, @AuthenticationPrincipal Jwt jwt) {
        return UserResponse.from(users.rename(CurrentUser.id(jwt), request.fullName()));
    }

    /** Answers with a new session for this browser. Every other one has just ended. */
    @PostMapping("/password")
    ResponseEntity<SessionResponse> changePassword(
            @Valid @RequestBody PasswordRequest request, HttpServletRequest http, @AuthenticationPrincipal Jwt jwt) {
        return cookie.respond(auth.changePassword(
                CurrentUser.id(jwt), request.currentPassword(), request.newPassword(), http.getRemoteAddr()));
    }
}
