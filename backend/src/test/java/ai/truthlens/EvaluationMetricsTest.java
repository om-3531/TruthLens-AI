package ai.truthlens;

import ai.truthlens.evaluation.EvaluationMetrics;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class EvaluationMetricsTest {

    @Test
    void computesPrecisionRecallAndF1() {
        var summary = EvaluationMetrics.computeBinaryMetrics(
                List.of(true, true, false, false),
                List.of(true, false, true, false)
        );
        assertEquals(0.5, summary.accuracy(), 1e-6);
        assertEquals(0.5, summary.precision(), 1e-6);
        assertEquals(0.5, summary.recall(), 1e-6);
        assertEquals(0.5, summary.f1Score(), 1e-6);
        assertEquals(4, summary.totalSamples());
    }
}

