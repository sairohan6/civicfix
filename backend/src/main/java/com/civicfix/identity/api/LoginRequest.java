package com.civicfix.identity.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record LoginRequest(
        @NotBlank(message = "Enter your email.") @Size(max = 254, message = "Use at most 254 characters.")
        String email,
        @NotBlank(message = "Enter your password.") @Size(max = 200, message = "Use at most 200 characters.")
        String password) {

    @Override
    public String toString() {
        return "LoginRequest[redacted]";
    }
}
