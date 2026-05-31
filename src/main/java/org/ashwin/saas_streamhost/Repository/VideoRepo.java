package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.Video;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface VideoRepo extends JpaRepository<Video, Long> {

    List<Video> findByCollectionId(Long collectionId);

    List<Video> findByTitleContainingIgnoreCase(String keyword);

    List<Video> findByUserId(Long userId);
}
