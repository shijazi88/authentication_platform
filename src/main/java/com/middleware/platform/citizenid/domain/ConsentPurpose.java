package com.middleware.platform.citizenid.domain;

/**
 * Why a service provider asks for consent. Sector-neutral: banks, telecom
 * operators, insurers and government services use the same list.
 */
public enum ConsentPurpose {
    /** Open an account (bank, wallet, telecom subscriber account). */
    ACCOUNT_OPENING,
    /** Register for a service (SIM line, insurance policy, utility, government service). */
    SERVICE_REGISTRATION,
    /** Refresh the identity data a provider already holds. */
    KYC_UPDATE
}
