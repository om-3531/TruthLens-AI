package ai.truthlens.repository;

import ai.truthlens.entity.ApiUsage;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApiUsageRepository extends JpaRepository<ApiUsage, Long> {
    long countBySuccessFalse();
}

