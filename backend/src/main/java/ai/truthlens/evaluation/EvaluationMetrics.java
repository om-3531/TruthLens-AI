package ai.truthlens.evaluation;

import java.util.List;

/**
 * Computes binary/multiclass classification metrics for the Phase 6 AI Evaluation harness.
 */
public final class EvaluationMetrics {

    private EvaluationMetrics() {}

    public record ClassificationSummary(
            double accuracy,
            double precision,
            double recall,
            double f1Score,
            int totalSamples
    ) {}

    public static ClassificationSummary computeBinaryMetrics(List<Boolean> expected, List<Boolean> predicted) {
        if (expected.size() != predicted.size() || expected.isEmpty()) {
            throw new IllegalArgumentException("Expected and predicted lists must be non-empty and equal length");
        }
        int tp = 0, fp = 0, fn = 0, tn = 0;
        for (int i = 0; i < expected.size(); i++) {
            boolean exp = Boolean.TRUE.equals(expected.get(i));
            boolean pred = Boolean.TRUE.equals(predicted.get(i));
            if (exp && pred) tp++;
            else if (!exp && pred) fp++;
            else if (exp && !pred) fn++;
            else tn++;
        }
        double accuracy = (double) (tp + tn) / expected.size();
        double precision = (tp + fp) == 0 ? 0.0 : (double) tp / (tp + fp);
        double recall = (tp + fn) == 0 ? 0.0 : (double) tp / (tp + fn);
        double f1 = (precision + recall) == 0 ? 0.0 : (2.0 * precision * recall) / (precision + recall);
        return new ClassificationSummary(accuracy, precision, recall, f1, expected.size());
    }
}

