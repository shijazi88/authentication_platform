package com.middleware.platform.webhook.domain;

import com.middleware.platform.common.crypto.EncryptedStringConverter;
import jakarta.persistence.*;
import lombok.*;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A service provider's URL that receives signed event notifications. */
@Entity
@Table(name = "webhook_endpoints")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class WebhookEndpoint {

    @Id
    @UuidGenerator
    @Column(name = "id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "tenant_id", nullable = false, updatable = false)
    private UUID tenantId;

    @Column(name = "url", nullable = false, length = 512)
    private String url;

    /** HMAC-SHA256 signing secret, shown to the provider once. */
    @Convert(converter = EncryptedStringConverter.class)
    @Column(name = "secret_enc", nullable = false, length = 512)
    private String secret;

    /** Event types to send; null or empty = all. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "events", columnDefinition = "json")
    private List<String> events;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "created_by", length = 255)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    public boolean wants(String eventType) {
        return events == null || events.isEmpty() || events.contains(eventType) || WebhookEvents.TEST.equals(eventType);
    }
}
