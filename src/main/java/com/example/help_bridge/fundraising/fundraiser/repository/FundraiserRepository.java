package com.example.help_bridge.fundraising.fundraiser.repository;

import java.time.LocalDateTime;
import java.util.Optional;

import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.List;

@Repository
public interface FundraiserRepository extends JpaRepository<Fundraiser, Long> {
    @Query("SELECT f FROM Fundraiser f WHERE f.requestId IN " +
            "(SELECT r.id FROM Request r WHERE r.fund.id = :fundId)")
    List<Fundraiser> findAllByFundId(@Param("fundId") Long fundId);

    @Query(value = "SELECT f FROM Fundraiser f WHERE f.requestId IN " +
            "(SELECT r.id FROM Request r WHERE r.fund.id = :fundId)",
            countQuery = "SELECT COUNT(f) FROM Fundraiser f WHERE f.requestId IN " +
                    "(SELECT r.id FROM Request r WHERE r.fund.id = :fundId)")
    Page<Fundraiser> findAllByFundId(
            @Param("fundId") Long fundId, Pageable pageable);

    @Query("""
            SELECT COUNT(f) FROM Fundraiser f
            WHERE f.status = com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus.CLOSED
              AND f.closedAt >= :from AND f.closedAt < :to
              AND f.requestId IN (SELECT r.id FROM Request r WHERE r.fund.id = :fundId)
            """)
    long countClosedByFundBetween(@Param("fundId") Long fundId,
                                  @Param("from") LocalDateTime from,
                                  @Param("to") LocalDateTime to);

    Optional<Fundraiser> findFirstByRequestIdOrderByIdAsc(Long requestId);

    boolean existsByRequestId(Long requestId);

    long countByStatusAndClosedAtAfter(FundraiserStatus status, LocalDateTime since);

    @Query("""
            SELECT COUNT(f) FROM Fundraiser f
            WHERE f.status = :pendingStatus AND f.createdAt < :cutoff
              AND NOT EXISTS (
                  SELECT a.id FROM FundraiserAssignment a
                  WHERE a.fundraiser = f AND a.status = :returnedStatus AND a.finishedAt >= :cutoff
              )
            """)
    long countAwaitingAssignmentSinceBefore(@Param("pendingStatus") FundraiserStatus pendingStatus,
                                            @Param("returnedStatus") AssignmentStatus returnedStatus,
                                            @Param("cutoff") LocalDateTime cutoff);
}
