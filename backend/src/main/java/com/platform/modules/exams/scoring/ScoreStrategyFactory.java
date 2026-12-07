package com.platform.modules.exams.scoring;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ScoreStrategyFactory {

    private final SimpleScoreStrategy simpleStrategy;
    private final EnemApproximationStrategy enemStrategy;

    public ScoreStrategy select(String examType, ScoreInput input) {
        if ("ENEM".equalsIgnoreCase(examType) && input.hasDifficultyData()) {
            return enemStrategy;
        }
        return simpleStrategy;
    }
}
