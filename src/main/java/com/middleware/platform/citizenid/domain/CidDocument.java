package com.middleware.platform.citizenid.domain;

import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

/** Result of the ID document scan at enrollment (spec §3.3). OCR text fields are envelope-encrypted. */
@Entity
@Table(name = "cid_documents")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class CidDocument {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "citizen_id", nullable = false, updatable = false)
    private UUID citizenId;

    @Enumerated(EnumType.STRING)
    @Column(name = "doc_type", nullable = false, length = 20)
    private DocumentType docType;

    /** Same peppered hash as {@link CidCitizen#getNationalNumberHash()}, so the two can be compared. */
    @Column(name = "ocr_national_number_hash", length = 64)
    private String ocrNationalNumberHash;

    @Column(name = "ocr_name_enc")
    private byte[] ocrNameEnc;

    @Column(name = "ocr_dob_enc")
    private byte[] ocrDobEnc;

    @Column(name = "expiry_date")
    private LocalDate expiryDate;

    @Column(name = "mrz_valid")
    private Boolean mrzValid;

    @Column(name = "tamper_score")
    private Integer tamperScore;

    @Enumerated(EnumType.STRING)
    @Column(name = "result", nullable = false, length = 20)
    private DocCheckResult result;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;
}
