package com.middleware.platform.citizenid.dto;

public record AdminCidCounts(long active, long pending, long suspended, long revoked, long reviewQueue) {}
