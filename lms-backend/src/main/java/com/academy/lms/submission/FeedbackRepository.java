package com.academy.lms.submission;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface FeedbackRepository extends JpaRepository<Feedback, Long> {

    Optional<Feedback> findBySubmissionId(Long submissionId);

    List<Feedback> findBySubmissionIdIn(Collection<Long> submissionIds);
}
