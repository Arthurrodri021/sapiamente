package com.platform.modules.exams.scoring;

import org.springframework.stereotype.Component;

@Component
public class EnemApproximationStrategy implements ScoreStrategy {

    @Override
    public ScoreResult calculate(ScoreInput input) {
        double percentage = input.total() > 0
            ? Math.round((double) input.correct() / input.total() * 10000.0) / 100.0
            : 0.0;

        int easyErrors = input.easyTotal() - input.easyCorrect();
        double coherenceScore = (input.easyCorrect() * 1.0)
            + (input.mediumCorrect() * 1.2)
            + (input.hardCorrect() * 1.5)
            - (easyErrors * 1.4);

        String coherence = classifyCoherence(coherenceScore, input.total());
        int[] range = estimateRange(percentage, coherence);

        ScoreResult.DifficultyBreakdown breakdown = new ScoreResult.DifficultyBreakdown(
            input.easyCorrect(), input.easyTotal(),
            input.mediumCorrect(), input.mediumTotal(),
            input.hardCorrect(), input.hardTotal()
        );

        return new ScoreResult(
            "ENEM_APPROXIMATION",
            percentage,
            input.correct(),
            input.total(),
            false,
            range[0],
            range[1],
            coherence,
            breakdown
        );
    }

    private String classifyCoherence(double score, int total) {
        if (total == 0) return "MEDIUM";
        double normalized = score / total;
        if (normalized >= 0.7) return "HIGH";
        if (normalized <= 0.3) return "LOW";
        return "MEDIUM";
    }

    private int[] estimateRange(double percentage, String coherence) {
        int base = (int) (300 + (percentage / 100.0) * 600);
        int adjustment = switch (coherence) {
            case "HIGH" -> 30;
            case "LOW"  -> -30;
            default     -> 0;
        };
        int center = Math.max(300, Math.min(900, base + adjustment));
        return new int[]{ Math.max(300, center - 25), Math.min(900, center + 25) };
    }
}
