package com.bugscope.agent;

import java.util.List;

/** Bir test senaryosu: hangi kural, neden onemli, hangi adimlar. */
public record Scenario(String rule, String title, String reason, List<Step> steps) {

    public Scenario withSteps(List<Step> newSteps) {
        return new Scenario(rule, title, reason, newSteps);
    }
}
