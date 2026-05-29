package com.fakenews.system.support;

import com.fakenews.system.dto.PredictionResponse;
import org.springframework.stereotype.Component;

import java.util.Comparator;
import java.util.List;
import java.util.Map;

@Component
public class ManualReviewPolicy {

    private static final double CONFIDENCE_THRESHOLD = 0.7;
    private static final double PROBABILITY_GAP_THRESHOLD = 0.2;

    public ReviewDecision evaluate(PredictionResponse response) {
        Double confidence = response.confidence();
        if (confidence != null && confidence < CONFIDENCE_THRESHOLD) {
            return new ReviewDecision(
                    true,
                    "Prediction confidence is below the manual review threshold."
            );
        }

        List<Double> sortedProbabilities = response.probabilities() == null
                ? List.of()
                : response.probabilities()
                .values()
                .stream()
                .filter(value -> value != null)
                .sorted(Comparator.reverseOrder())
                .toList();

        if (sortedProbabilities.size() >= 2) {
            double probabilityGap = sortedProbabilities.get(0) - sortedProbabilities.get(1);
            if (probabilityGap < PROBABILITY_GAP_THRESHOLD) {
                return new ReviewDecision(
                        true,
                        "The probability gap between the top two labels is too small."
                );
            }
        }

        return new ReviewDecision(false, null);
    }

    public record ReviewDecision(boolean needed, String reason) {
    }
}
