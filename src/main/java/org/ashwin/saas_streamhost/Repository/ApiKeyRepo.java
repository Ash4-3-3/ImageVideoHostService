package org.ashwin.saas_streamhost.Repository;

import org.ashwin.saas_streamhost.model.ApiKey;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ApiKeyRepo extends JpaRepository<ApiKey, Long> {

    Optional<ApiKey> findByKeyValueAndActiveTrue(String keyValue);

    List<ApiKey> findByUserId(Long userId);

    long countByUserIdAndActiveTrue(Long userId);
}
