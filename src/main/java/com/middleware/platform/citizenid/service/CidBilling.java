package com.middleware.platform.citizenid.service;

import com.middleware.platform.catalog.domain.ServiceOperation;
import com.middleware.platform.catalog.service.CatalogService;
import com.middleware.platform.common.error.ErrorCode;
import com.middleware.platform.common.tenant.TenantContext;
import com.middleware.platform.subscription.dto.ResolvedEntitlement;
import com.middleware.platform.subscription.service.EntitlementService;
import com.middleware.platform.transactions.domain.Transaction;
import com.middleware.platform.transactions.repo.TransactionRepository;
import com.middleware.platform.transactions.service.TransactionService;
import com.middleware.platform.wallet.service.WalletService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Billing for CID operations through the existing pipeline: plan entitlement →
 * transaction → wallet → billing event. The price is held when the work starts
 * and kept only on success; anything else is refunded (spec §9).
 */
@Service
@RequiredArgsConstructor
public class CidBilling {

    public static final String SERVICE = "CITIZEN_ID";

    private final EntitlementService entitlements;
    private final CatalogService catalog;
    private final TransactionService transactions;
    private final TransactionRepository transactionRepository;
    private final WalletService wallets;

    @Value("${platform.wallet.prepaid-enforced:true}")
    private boolean prepaidEnforced;

    /** The provider's plan must include the operation and its wallet must cover it. */
    public ResolvedEntitlement check(TenantContext.TenantInfo tenant, String operation) {
        ResolvedEntitlement e = entitlements.resolve(tenant.tenantId(), SERVICE, operation);
        if (prepaidEnforced && !tenant.walletUnlimited()) {
            wallets.assertCanDebit(tenant.tenantId(), e.unitPriceMinor());
        }
        return e;
    }

    /**
     * Several operations at once (a challenge's steps): each must be in the plan,
     * and the wallet must cover them together.
     */
    public Map<String, ResolvedEntitlement> checkAll(TenantContext.TenantInfo tenant, Collection<String> operations) {
        Map<String, ResolvedEntitlement> out = new LinkedHashMap<>();
        for (String op : operations) {
            out.put(op, entitlements.resolve(tenant.tenantId(), SERVICE, op));
        }
        if (prepaidEnforced && !tenant.walletUnlimited()) {
            wallets.assertCanDebit(tenant.tenantId(),
                    out.values().stream().mapToLong(ResolvedEntitlement::unitPriceMinor).sum());
        }
        return out;
    }

    /** Opens the transaction and holds the price. Joins the caller's database transaction. */
    public Transaction hold(TenantContext.TenantInfo tenant, String operation, ResolvedEntitlement e) {
        ServiceOperation op = catalog.getOperation(SERVICE, operation);
        Transaction tx = transactions.begin(tenant.tenantId(), tenant.credentialId(), e.subscriptionId(),
                op.getServiceId(), op.getId(), e.unitPriceMinor(), e.currency());
        if (prepaidEnforced) {
            wallets.reserve(tenant.tenantId(), e.unitPriceMinor(), e.currency(), tx.getId(), tenant.walletUnlimited());
        }
        return tx;
    }

    /** Keeps the held price and emits the billing event. */
    public void succeed(UUID transactionId, String providerRequestId, long latencyMs,
                        Object request, Object response, Object providerResponse) {
        Transaction tx = transactionRepository.findById(transactionId).orElseThrow();
        transactions.completeSuccess(tx, providerRequestId, latencyMs, request, response, null, providerResponse);
    }

    /** Refunds the held price and records why the operation was not billed. */
    public void release(UUID tenantId, UUID transactionId, long amountMinor, ErrorCode code, String message,
                        Object request) {
        Transaction tx = transactionRepository.findById(transactionId).orElseThrow();
        if (prepaidEnforced) {
            wallets.reverse(tenantId, amountMinor, transactionId);
        }
        transactions.completeFailed(tx, code, message, request, null, null, null);
    }
}
