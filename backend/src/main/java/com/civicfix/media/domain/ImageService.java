package com.civicfix.media.domain;

import com.civicfix.common.errors.InvalidFieldException;
import com.civicfix.common.errors.NotFoundException;
import com.civicfix.issue.domain.IssueService;
import com.civicfix.media.data.ImageRepository;
import com.civicfix.media.data.ImageStorage;
import java.time.Clock;
import java.time.Duration;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ImageService {

    private static final Logger log = LoggerFactory.getLogger(ImageService.class);

    private final ImageRepository images;
    private final ImageStorage storage;
    private final PhotoProcessor processor;
    private final IssueService issues;
    private final Clock clock;

    ImageService(
            ImageRepository images,
            ImageStorage storage,
            PhotoProcessor processor,
            IssueService issues,
            Clock clock) {
        this.images = images;
        this.storage = storage;
        this.processor = processor;
        this.issues = issues;
        this.clock = clock;
    }

    /**
     * Cleans and writes photos, and returns their storage keys. Call it before opening a transaction:
     * image work is slow and should not hold a database connection. If the transaction then fails, the
     * cleanup job removes the files.
     */
    public List<String> store(List<byte[]> uploads) {
        // Process all of them first, so one bad photo means nothing is written.
        List<byte[]> clean = uploads.stream().map(processor::toCleanJpeg).toList();
        return clean.stream().map(storage::write).toList();
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void attachToReport(List<String> storageKeys, long issueId, long reportId, long uploadedBy) {
        images.saveAll(storageKeys.stream()
                .map(key -> Image.ofReport(issueId, reportId, uploadedBy, key, clock.instant()))
                .toList());
    }

    @Transactional(readOnly = true)
    public Map<Long, List<Long>> idsByReport(Collection<Long> reportIds) {
        return images.findByReportIdInOrderById(reportIds).stream()
                .collect(Collectors.groupingBy(
                        Image::getReportId, Collectors.mapping(Image::getId, Collectors.toList())));
    }

    /** The issue's report photos, by report. */
    public Map<Long, List<ReportPhoto>> byReport(long issueId) {
        return images.findByIssueIdAndKindOrderById(issueId, ImageKind.REPORT).stream()
                .collect(Collectors.groupingBy(Image::getReportId, Collectors.mapping(
                        i -> new ReportPhoto(i.getId(), i.isPubliclyVisible()), Collectors.toList())));
    }

    /** Approves these report photos of the issue and no others, so an approval can also be taken back. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void approveExactly(long issueId, Set<Long> photoIds) {
        List<Image> photos = images.findByIssueIdAndKindOrderById(issueId, ImageKind.REPORT);
        if (!photos.stream().map(Image::getId).collect(Collectors.toSet()).containsAll(photoIds)) {
            throw new InvalidFieldException("approvedPhotoIds", "A photo does not belong to this issue.");
        }
        photos.forEach(photo -> photo.setPubliclyVisible(photoIds.contains(photo.getId())));
    }

    /** Part of a merge, see ReviewService. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void moveToIssue(long issueId, long targetId) {
        images.moveToIssue(issueId, targetId);
    }

    /**
     * For the uploader and the admins of the issue's department. Workers follow in milestone 5.
     * Someone else's photo gives the same answer as a missing one, so ids cannot be probed.
     */
    public byte[] load(long imageId, long userId) {
        Image image = images.findById(imageId)
                .filter(i -> i.getUploadedBy() == userId || issues.canManage(userId, i.getIssueId()))
                .orElseThrow(() -> new NotFoundException("Photo not found."));
        return storage.read(image.getStorageKey());
    }

    /** The day of grace keeps it away from uploads whose transaction has not committed yet. */
    @Scheduled(cron = "${civicfix.media.orphan-cleanup-cron}")
    public void deleteOrphans() {
        List<String> old = storage.keysOlderThan(clock.instant().minus(Duration.ofDays(1)));
        int deleted = 0;
        for (int from = 0; from < old.size(); from += 1000) {
            List<String> batch = old.subList(from, Math.min(from + 1000, old.size()));
            Set<String> used = images.findExistingKeys(batch);
            for (String key : batch) {
                if (!used.contains(key)) {
                    storage.delete(key);
                    deleted++;
                }
            }
        }
        log.info("Deleted {} photo files that no report uses", deleted);
    }
}
