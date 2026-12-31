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
    private final List<PhotoAccess> access;
    private final Clock clock;

    ImageService(
            ImageRepository images,
            ImageStorage storage,
            PhotoProcessor processor,
            IssueService issues,
            List<PhotoAccess> access,
            Clock clock) {
        this.images = images;
        this.storage = storage;
        this.processor = processor;
        this.issues = issues;
        this.access = access;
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
    public Map<Long, List<IssuePhoto>> byReport(long issueId) {
        return images.findByIssueIdAndKindOrderById(issueId, ImageKind.REPORT).stream()
                .collect(Collectors.groupingBy(Image::getReportId, Collectors.mapping(
                        i -> new IssuePhoto(i.getId(), i.isPubliclyVisible()), Collectors.toList())));
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public void attachToRound(List<String> storageKeys, long issueId, long uploadedBy, ImageKind kind, int round) {
        images.saveAll(storageKeys.stream()
                .map(key -> Image.ofRound(issueId, uploadedBy, kind, round, key, clock.instant()))
                .toList());
    }

    /** @param location null if it was not shared */
    @Transactional(propagation = Propagation.MANDATORY)
    public void attachRepair(
            List<String> storageKeys, long issueId, long workerId, int round, RepairLocation location) {
        images.saveAll(storageKeys.stream()
                .map(key -> Image.ofRepair(issueId, workerId, round, key, location, clock.instant()))
                .toList());
    }

    /**
     * Where each issue's current repair was photographed from. Issues without a repair or without a
     * shared location are left out.
     *
     * @param rounds the current round by issue
     */
    public Map<Long, RepairLocation> repairLocations(Map<Long, Integer> rounds) {
        return images.findByIssueIdInAndKind(rounds.keySet(), ImageKind.AFTER).stream()
                .filter(i -> i.getResolutionRound().equals(rounds.get(i.getIssueId())))
                .filter(i -> i.getRepairLocation() != null)
                .collect(Collectors.toMap(Image::getIssueId, Image::getRepairLocation, (first, same) -> first));
    }

    public List<Long> idsOfRound(long issueId, ImageKind kind, int round) {
        return idsByRound(issueId, kind).getOrDefault(round, List.of());
    }

    public Map<Integer, List<Long>> idsByRound(long issueId, ImageKind kind) {
        return images.findByIssueIdAndKindOrderById(issueId, kind).stream()
                .collect(Collectors.groupingBy(
                        Image::getResolutionRound, Collectors.mapping(Image::getId, Collectors.toList())));
    }

    /** Photos of the finished work, for the admin to approve. */
    public List<IssuePhoto> afterPhotos(long issueId, int round) {
        return images.findByIssueIdAndKindOrderById(issueId, ImageKind.AFTER).stream()
                .filter(i -> i.getResolutionRound() == round)
                .map(i -> new IssuePhoto(i.getId(), i.isPubliclyVisible())).toList();
    }

    /** Approved photos by issue. Callers must leave out issues that are not public. */
    public Map<Long, List<PublicPhoto>> approved(Collection<Long> issueIds) {
        return images.findByIssueIdInAndPubliclyVisibleTrueOrderById(issueIds).stream()
                .collect(Collectors.groupingBy(Image::getIssueId, Collectors.mapping(
                        i -> new PublicPhoto(i.getId(), i.getKind(), i.getResolutionRound()), Collectors.toList())));
    }

    /** An unapproved photo gives the same answer as a missing one. */
    public byte[] loadPublic(long imageId) {
        Image image = images.findById(imageId)
                .filter(i -> i.isPubliclyVisible() && issues.isPublic(i.getIssueId()))
                .orElseThrow(() -> new NotFoundException("Photo not found."));
        return storage.read(image.getStorageKey());
    }

    /**
     * Approves these photos of the issue and no others, so an approval can also be taken back. Dispute
     * photos are for the team and never become public.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public void approveExactly(long issueId, Set<Long> photoIds) {
        List<Image> photos =
                images.findByIssueIdAndKindInOrderById(issueId, List.of(ImageKind.REPORT, ImageKind.AFTER));
        if (!photos.stream().map(Image::getId).collect(Collectors.toSet()).containsAll(photoIds)) {
            throw new InvalidFieldException("approvedPhotoIds", "A photo does not belong to this issue.");
        }
        photos.forEach(photo -> photo.setPubliclyVisible(photoIds.contains(photo.getId())));
    }

    /** Part of a merge, see ReviewService. Photos of earlier repairs stay with the issue they belong to. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void moveReportPhotos(long issueId, long targetId) {
        images.moveReportPhotos(issueId, targetId);
    }

    /**
     * For the uploader, the issue's admins, and whoever a {@link PhotoAccess} rule lets in.
     * Someone else's photo gives the same answer as a missing one, so ids cannot be probed.
     */
    public byte[] load(long imageId, long userId) {
        Image image = images.findById(imageId)
                .filter(i -> i.getUploadedBy() == userId || issues.canManage(userId, i.getIssueId())
                        || access.stream().anyMatch(a -> a.allows(userId, i.getIssueId(), i.getKind())))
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
