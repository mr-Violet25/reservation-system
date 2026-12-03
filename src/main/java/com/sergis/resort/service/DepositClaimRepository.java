package com.sergis.resort.service;

import com.sergis.resort.model.DepositClaim;

import java.util.List;
import java.util.Optional;

/** Persistence for deposits claimed through the online booking form. */
public interface DepositClaimRepository {

    /** Claims still waiting for a staff decision, oldest first. */
    List<DepositClaim> pending();

    /** One claim, or empty when it was already reviewed or removed. */
    Optional<DepositClaim> findPending(int id);

    /** @return rows changed: 0 means someone else reviewed it first */
    int markAccepted(int id, int reviewedBy);

    int markRejected(int id, int reviewedBy);
}
