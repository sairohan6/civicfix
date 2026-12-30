package com.civicfix.identity.api;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

record RegisterRequest(
        @NotBlank(message = "Enter your name.") @Size(max = 100, message = "Use at most 100 characters.")
        String fullName,

        @NotBlank(message = "Enter your email.") @Email(message = "Enter a valid email.")
        @Size(max = 254, message = "Use at most 254 characters.")
        String email,

        @NotNull(message = "Choose a password.") @Size(min = 8, message = "Use at least 8 characters.")
        @MaxBytes(value = 72, message = "This password is too long. Use at most 72 characters.")
        String password) {

    @Override
    public String toString() {
        return "RegisterRequest[redacted]";
    }
}
