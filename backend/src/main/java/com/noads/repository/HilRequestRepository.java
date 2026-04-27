package com.noads.repository;

import com.noads.entity.HilRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface HilRequestRepository extends JpaRepository<HilRequest, Long> {

    List<HilRequest> findBySessionIdOrderByCheckpointNoAsc(Long sessionId);

    Optional<HilRequest> findBySessionIdAndCheckpointNo(Long sessionId, Integer checkpointNo);
}
