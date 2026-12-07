package com.platform.config;

import com.platform.shared.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class DatabaseWarmup implements ApplicationRunner {

    private final UserRepository userRepository;

    @Override
    public void run(ApplicationArguments args) {
        try {
            userRepository.count();
            log.info("event=db_warmup status=ok");
        } catch (Exception e) {
            log.warn("event=db_warmup status=failed error={}", e.getMessage());
        }
    }
}
