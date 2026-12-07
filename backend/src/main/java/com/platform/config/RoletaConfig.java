package com.platform.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Data
@Component
@ConfigurationProperties(prefix = "platform.roleta")
public class RoletaConfig {
    private boolean livesGate = false;
    private int maxLives = 5;
    private int adFreq = 5;
    private int adaptTrigger = 3;
    private int regenSec = 300;
}
