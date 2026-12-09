package com.middleware.platform.citizenid.service;

import com.middleware.platform.citizenid.domain.ActionType;
import com.middleware.platform.citizenid.domain.VerificationMethod;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Turns an action and the provider's requested method into the ordered steps
 * (spec §8). The action's default steps are the platform floor; a provider may
 * ask for something stronger, never weaker.
 */
public final class RiskPolicy {

    /**
     * @param steps  the steps in order
     * @param raised true when the policy asked for more than the provider did
     */
    public record Plan(List<VerificationMethod> steps, boolean raised) {}

    private RiskPolicy() {}

    public static Plan plan(ActionType action, VerificationMethod requested) {
        List<VerificationMethod> steps = new ArrayList<>(action.defaultSteps());
        int strongest = steps.stream().mapToInt(VerificationMethod::rank).max().orElse(0);
        if (requested != null && requested.rank() > strongest) {
            steps.add(requested);
        }
        // Once the device signs a step, a code adds nothing.
        if (steps.size() > 1) {
            steps.remove(VerificationMethod.OTP);
        }
        steps.sort(Comparator.comparingInt(VerificationMethod::rank));
        boolean raised = requested != null && steps.stream().anyMatch(m -> m.rank() > requested.rank());
        return new Plan(List.copyOf(steps), raised);
    }
}
