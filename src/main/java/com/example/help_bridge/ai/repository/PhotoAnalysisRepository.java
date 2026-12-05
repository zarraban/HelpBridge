package com.example.help_bridge.ai.repository;

import com.example.help_bridge.ai.entity.PhotoAnalysis;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PhotoAnalysisRepository extends JpaRepository<PhotoAnalysis, Long> {
    Page<PhotoAnalysis> findByVolunteerIdOrderByProcessedAtDescIdDesc(long volunteerId, Pageable pageable);
}
