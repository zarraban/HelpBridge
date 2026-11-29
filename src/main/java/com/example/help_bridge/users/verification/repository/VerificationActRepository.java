package com.example.help_bridge.users.verification.repository;

import com.example.help_bridge.users.verification.entity.VerificationAct;
import org.springframework.data.jpa.repository.JpaRepository;

public interface VerificationActRepository extends JpaRepository<VerificationAct, Long> {
    void deleteByFundId(Long fundId);

    java.util.Optional<VerificationAct> findFirstByFundIdOrderByIdDesc(Long fundId);
}