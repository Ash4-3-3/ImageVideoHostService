package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.Image;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ImageRepo extends JpaRepository<Image, Long> {

    List<Image> findByUserId(Long userId);

    Page<Image> findByUserId(Long userId, Pageable pageable);

    List<Image> findByCollectionId(Long collectionId);

    @Query("SELECT COALESCE(SUM(i.size), 0) FROM Image i WHERE i.user.id = :userId")
    Long sumSizeByUserId(@Param("userId") Long userId);
}
