package com.bugscope.agent;

import java.util.List;

/**
 * Kalan bir senaryo icin yapay zekanin yorumu.
 *
 * @param scenarioWrong true: senaryo yanlis yazilmis, false: uygulama hatali gorunuyor
 * @param fixedSteps    senaryo yanlissa duzeltilmis adimlar
 */
public record Evaluation(boolean scenarioWrong, String explanation, String severity, List<Step> fixedSteps) {
}
