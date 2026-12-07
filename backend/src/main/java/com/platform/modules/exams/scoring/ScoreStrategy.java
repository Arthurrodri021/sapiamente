package com.platform.modules.exams.scoring;

public interface ScoreStrategy {
    ScoreResult calculate(ScoreInput input);
}
