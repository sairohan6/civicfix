package com.civicfix.media.data;

import com.civicfix.media.domain.Image;
import com.civicfix.media.domain.ImageKind;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

public interface ImageRepository extends JpaRepository<Image, Long> {

    List<Image> findByReportIdInOrderById(Collection<Long> reportIds);

    List<Image> findByIssueIdInAndPubliclyVisibleTrueOrderById(Collection<Long> issueIds);

    List<Image> findByIssueIdInAndKind(Collection<Long> issueIds, ImageKind kind);

    List<Image> findByIssueIdAndKindInOrderById(Long issueId, Collection<ImageKind> kinds);

    List<Image> findByIssueIdAndKindOrderById(Long issueId, ImageKind kind);

    @Modifying
    @Query("""
            update Image i set i.issueId = :targetId
            where i.issueId = :issueId and i.kind = com.civicfix.media.domain.ImageKind.REPORT
            """)
    void moveReportPhotos(long issueId, long targetId);

    @Query("select i.storageKey from Image i where i.storageKey in :keys")
    Set<String> findExistingKeys(Collection<String> keys);
}
