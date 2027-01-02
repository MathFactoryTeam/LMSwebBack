package com.academy.lms.notification.push;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

public interface PushSubscriptionRepository extends JpaRepository<PushSubscription, Long> {

    List<PushSubscription> findByMemberIdOrderByIdAsc(Long memberId);

    Optional<PushSubscription> findByEndpoint(String endpoint);

    Optional<PushSubscription> findByEndpointAndMemberId(String endpoint, Long memberId);

    @Transactional
    @Modifying
    @Query("delete from PushSubscription s where s.endpoint = :endpoint and s.memberId = :memberId")
    int deleteDevice(@Param("endpoint") String endpoint, @Param("memberId") Long memberId);
}
