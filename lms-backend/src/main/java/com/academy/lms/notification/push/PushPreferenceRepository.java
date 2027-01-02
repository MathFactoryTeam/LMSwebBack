package com.academy.lms.notification.push;

import org.springframework.data.jpa.repository.JpaRepository;

public interface PushPreferenceRepository extends JpaRepository<PushPreference, Long> {
}
