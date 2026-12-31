package com.civicfix.workforce.api;

import com.civicfix.common.security.CurrentUser;
import com.civicfix.common.web.Uploads;
import com.civicfix.issue.domain.StaffIssue;
import com.civicfix.workforce.domain.SentFrom;
import com.civicfix.workforce.domain.TaskDetails;
import com.civicfix.workforce.domain.TaskService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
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
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1")
class TaskController {

    record StartRequest(@NotNull Long version) {}

    record ResolveRequest(
            @NotNull Long version,
            @NotNull(message = "Add at least one photo of the finished work.")
            @Size(min = 1, max = 3, message = "Add 1 to 3 photos.")
            List<MultipartFile> photos,

            /* All three, or none if the browser gave no location. */
            @DecimalMin("-90") @DecimalMax("90") Double latitude,
            @DecimalMin("-180") @DecimalMax("180") Double longitude,
            @DecimalMin("0") @DecimalMax("10000000") Double accuracyM) {

        SentFrom sentFrom() {
            return latitude == null || longitude == null || accuracyM == null
                    ? null : new SentFrom(latitude, longitude, accuracyM);
        }

        /** The worker's location must not end up in a log. */
        @Override
        public String toString() {
            return "ResolveRequest[version=" + version + "]";
        }
    }

    private final TaskService tasks;

    TaskController(TaskService tasks) {
        this.tasks = tasks;
    }

    @GetMapping("/worker/tasks")
    List<StaffIssue> tasks(@AuthenticationPrincipal Jwt jwt) {
        return tasks.tasks(CurrentUser.id(jwt));
    }

    @GetMapping("/worker/tasks/{id}")
    TaskDetails task(@PathVariable long id, @AuthenticationPrincipal Jwt jwt) {
        return tasks.task(CurrentUser.id(jwt), id);
    }

    @PostMapping("/issues/{id}/start")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void start(@PathVariable long id, @Valid @RequestBody StartRequest r, @AuthenticationPrincipal Jwt jwt) {
        tasks.start(CurrentUser.id(jwt), id, r.version());
    }

    @PostMapping(path = "/issues/{id}/resolve", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void resolve(@PathVariable long id, @Valid @ModelAttribute ResolveRequest r, @AuthenticationPrincipal Jwt jwt) {
        tasks.resolve(CurrentUser.id(jwt), id, r.version(), Uploads.bytes(r.photos()), r.sentFrom());
    }
}
