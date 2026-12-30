package com.civicfix.report.api;

import com.civicfix.common.validation.TextLength;
import com.civicfix.report.domain.NewReport;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.web.multipart.MultipartFile;

/** Multipart form fields. */
record SubmitReportRequest(
        @NotNull(message = "Choose a category.")
        Long categoryId,

        @NotNull(message = "Describe the problem.") @TextLength(min = 10, max = 2000)
        String description,

        @NotNull(message = "Set the location.")
        @DecimalMin(value = "-90", message = "This is not a valid latitude.")
        @DecimalMax(value = "90", message = "This is not a valid latitude.")
        Double latitude,

        @NotNull(message = "Set the location.")
        @DecimalMin(value = "-180", message = "This is not a valid longitude.")
        @DecimalMax(value = "180", message = "This is not a valid longitude.")
        Double longitude,

        /* Left out when the citizen placed the pin by hand. */
        @DecimalMin(value = "0", message = "This is not a valid accuracy.")
        @DecimalMax(value = "10000000", message = "This is not a valid accuracy.")
        Float gpsAccuracyM,

        @NotNull(message = "Add at least one photo.") @Size(min = 1, max = 3, message = "Add 1 to 3 photos.")
        List<MultipartFile> photos,

        /* Set when the citizen says it is the same problem as this issue. */
        Long joinIssueId,

        /* Nearby issues the citizen was shown and says are different problems. */
        @Size(max = 100, message = "Too many issues.")
        Set<Long> seenIssueIds) {

    NewReport toDomain(UUID idempotencyKey) {
        return new NewReport(
                idempotencyKey, categoryId, description.strip().replace("\r\n", "\n"),
                latitude, longitude, gpsAccuracyM,
                photos.stream().map(SubmitReportRequest::bytes).toList(),
                joinIssueId, seenIssueIds == null ? Set.of() : Set.copyOf(seenIssueIds));
    }

    private static byte[] bytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @Override
    public String toString() {
        return "SubmitReportRequest[categoryId=" + categoryId + "]";
    }
}
