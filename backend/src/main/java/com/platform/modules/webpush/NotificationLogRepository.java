package com.platform.modules.webpush;

import com.platform.modules.webpush.entity.NotificationLog;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.UUID;

public interface NotificationLogRepository extends JpaRepository<NotificationLog, UUID> {

    boolean existsByUserIdAndTypeAndDedupKey(UUID userId, String type, String dedupKey);
}
