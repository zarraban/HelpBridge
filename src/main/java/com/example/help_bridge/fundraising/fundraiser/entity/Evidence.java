package com.example.help_bridge.fundraising.fundraiser.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.ToString;

import java.time.LocalDateTime;

@Entity
@Table(name = "evidences")
@Getter
@Setter
@NoArgsConstructor
public class Evidence {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "fundraiser_id", nullable = false)
    private Fundraiser fundraiser;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assignment_id")
    private FundraiserAssignment assignment;

    @Column(name = "receipt_number", length = 50)
    private String receiptNumber;

    @Column(name = "recipient_feedback", length = 1000)
    private String recipientFeedback;

    @Column(name = "attachment_url", length = 500)
    private String attachmentUrl;

    /** Name of the collection report, e.g. "Звіт про збір на лікування, жовтень". */
    @Column(name = "report_title", length = 200)
    private String reportTitle;

    /** What the report covers: the date or period, what was bought, anything the reader should know. */
    @Column(name = "report_description", length = 1000)
    private String reportDescription;

    /** Link to the report itself (for example a Google Drive document). */
    @Column(name = "report_url", length = 500)
    private String reportUrl;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;
}
