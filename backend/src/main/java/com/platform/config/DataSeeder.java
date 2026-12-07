package com.platform.config;

import com.platform.shared.entity.Role;
import com.platform.shared.repository.RoleRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class DataSeeder {

    private final RoleRepository roleRepository;

    @EventListener(ApplicationReadyEvent.class)
    @Transactional
    public void seed() {
        seedRoles();
    }

    private void seedRoles() {
        List<String> required = List.of("STUDENT", "ADMIN", "TEACHER", "CONTENT_REVIEWER");
        for (String name : required) {
            if (roleRepository.findByName(name).isEmpty()) {
                Role role = new Role();
                role.setName(name);
                roleRepository.save(role);
                log.info("event=role_seeded name={}", name);
            }
        }
    }
}
