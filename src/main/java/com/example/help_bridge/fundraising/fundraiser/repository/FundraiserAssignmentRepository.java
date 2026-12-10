package com.example.help_bridge.fundraising.fundraiser.repository;
import com.example.help_bridge.fundraising.fundraiser.entity.FundraiserAssignment;
import com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;

@Repository
public interface FundraiserAssignmentRepository extends JpaRepository<FundraiserAssignment, Long> {
    @Query("""
            SELECT a.volunteerId, COUNT(DISTINCT a.fundraiser.id) FROM FundraiserAssignment a
            WHERE a.volunteerId IN :volunteerIds
              AND a.status = com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus.ACTIVE
            GROUP BY a.volunteerId
            """)
    List<Object[]> countActiveFundraisersByVolunteerIds(@Param("volunteerIds") Collection<Long> volunteerIds);

    @EntityGraph(attributePaths = "fundraiser")
    @Query("SELECT a FROM FundraiserAssignment a WHERE a.fundraiser.id = :fundraiserId")
    List<FundraiserAssignment> findByFundraiserId(@Param("fundraiserId") Long fundraiserId);
    @EntityGraph(attributePaths = "fundraiser")
    List<FundraiserAssignment> findByVolunteerId(Long volunteerId);
    @Query("""
            SELECT COUNT(a) > 0 FROM FundraiserAssignment a
            WHERE a.fundraiser.id = :fundraiserId AND a.volunteerId = :volunteerId AND a.status = :status
            """)
    boolean existsByFundraiserIdAndVolunteerIdAndStatus(@Param("fundraiserId") Long fundraiserId,
                                                       @Param("volunteerId") Long volunteerId,
                                                       @Param("status") AssignmentStatus status);
    @Query("SELECT COUNT(a) > 0 FROM FundraiserAssignment a WHERE a.fundraiser.id = :fundraiserId AND a.status = :status")
    boolean existsByFundraiserIdAndStatus(@Param("fundraiserId") Long fundraiserId,
                                         @Param("status") AssignmentStatus status);

    @Query("""
            SELECT a.volunteerId, COUNT(DISTINCT a.fundraiser.id) FROM FundraiserAssignment a
            WHERE a.status = com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus.COMPLETED
              AND a.fundraiser.status = com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus.CLOSED
              AND a.finishedAt >= :from AND a.finishedAt < :to
              AND a.fundraiser.requestId IN (SELECT r.id FROM Request r WHERE r.fund.id = :fundId)
            GROUP BY a.volunteerId
            ORDER BY COUNT(DISTINCT a.fundraiser.id) DESC
            """)
    List<Object[]> countClosedPerVolunteerByFundBetween(@Param("fundId") Long fundId,
                                                         @Param("from") LocalDateTime from,
                                                         @Param("to") LocalDateTime to);

    @Query("""
            SELECT DISTINCT f FROM FundraiserAssignment a JOIN a.fundraiser f
            WHERE a.volunteerId = :volunteerId
              AND a.status = com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus.COMPLETED
              AND f.status = com.example.help_bridge.fundraising.fundraiser.entity.FundraiserStatus.CLOSED
              AND a.finishedAt >= :from AND a.finishedAt < :to
              AND f.requestId IN (SELECT r.id FROM Request r WHERE r.fund.id = :fundId)
            ORDER BY f.closedAt DESC
            """)
    List<com.example.help_bridge.fundraising.fundraiser.entity.Fundraiser> findClosedByVolunteerForFundBetween(
            @Param("volunteerId") Long volunteerId, @Param("fundId") Long fundId,
            @Param("from") LocalDateTime from, @Param("to") LocalDateTime to);

    boolean existsByVolunteerIdAndStatus(Long volunteerId, AssignmentStatus status);

    @Query("""
            SELECT COUNT(DISTINCT a.fundraiser.id) FROM FundraiserAssignment a
            WHERE a.volunteerId = :volunteerId
              AND a.status = :status
              AND a.finishedAt >= :from AND a.finishedAt < :to
            """)
    long countDistinctFundraisersFinishedBetween(@Param("volunteerId") Long volunteerId,
                                                 @Param("status") AssignmentStatus status,
                                                 @Param("from") LocalDateTime from,
                                                 @Param("to") LocalDateTime to);

    long countByVolunteerIdAndStatus(Long volunteerId, AssignmentStatus status);

    @Query("""
            SELECT COALESCE(SUM(r.amount), 0) FROM FundraiserAssignment a
            JOIN a.fundraiser f
            JOIN Request r ON r.id = f.requestId
            WHERE a.volunteerId = :volunteerId
              AND a.status = com.example.help_bridge.fundraising.fundraiser.entity.AssignmentStatus.COMPLETED
              AND a.finishedAt >= :from AND a.finishedAt < :to
            """)
    java.math.BigDecimal sumClosedAmountBetween(@Param("volunteerId") Long volunteerId,
                                                @Param("from") LocalDateTime from,
                                                @Param("to") LocalDateTime to);

    @Query("""
            SELECT COUNT(e) FROM Evidence e
            WHERE e.fundraiser.id IN (
                SELECT a.fundraiser.id FROM FundraiserAssignment a WHERE a.volunteerId = :volunteerId
            )
            """)
    long countEvidencesByVolunteerId(@Param("volunteerId") Long volunteerId);
}
