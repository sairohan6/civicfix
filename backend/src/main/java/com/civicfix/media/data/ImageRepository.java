package com.civicfix.media.data;

import com.civicfix.media.domain.Image;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

public interface ImageRepository extends JpaRepository<Image, Long> {

    List<Image> findByReportIdInOrderById(Collection<Long> reportIds);

    Optional<Image> findByIdAndUploadedBy(Long id, Long uploadedBy);

    @Query("select i.storageKey from Image i where i.storageKey in :keys")
    Set<String> findExistingKeys(Collection<String> keys);
}
