package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.Video;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VideoRepo extends JpaRepository<Video, Long> {

    List<Video> findByCollectionId(Long collectionId);

    List<Video> findByTitleContainingIgnoreCase(String keyword);

    Page<Video> findByTitleContainingIgnoreCase(String keyword, Pageable pageable);

    Page<Video> findByUserIdAndTitleContainingIgnoreCase(Long userId, String keyword, Pageable pageable);

    Page<Video> findByUserIdAndOrganizationIsNullAndTitleContainingIgnoreCase(Long userId, String keyword, Pageable pageable);

    Page<Video> findByOrganizationIdAndTitleContainingIgnoreCase(Long organizationId, String keyword, Pageable pageable);

    List<Video> findByUserId(Long userId);

    Page<Video> findByUserId(Long userId, Pageable pageable);

    Page<Video> findByUserIdAndOrganizationIsNull(Long userId, Pageable pageable);

    Page<Video> findByOrganizationId(Long organizationId, Pageable pageable);

    @Query("SELECT COALESCE(SUM(v.size), 0) FROM Video v WHERE v.user.id = :userId OR (v.organization IS NOT NULL AND v.organization.owner.id = :userId)")
    Long sumSizeByUserId(@Param("userId") Long userId);
}
