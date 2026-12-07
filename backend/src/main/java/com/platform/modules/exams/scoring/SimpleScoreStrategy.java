package com.platform.modules.exams.scoring;

import org.springframework.stereotype.Component;

@Component
public class SimpleScoreStrategy implements ScoreStrategy {

    @Override
    public ScoreResult calculate(ScoreInput input) {
        double percentage = input.total() > 0
            ? Math.round((double) input.correct() / input.total() * 10000.0) / 100.0
            : 0.0;
        return new ScoreResult("SIMPLE", percentage, input.correct(), input.total(), false,
            null, null, null, null);
    }
}
