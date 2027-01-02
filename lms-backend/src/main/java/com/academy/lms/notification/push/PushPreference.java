package com.academy.lms.notification.push;

import com.academy.lms.notification.NotificationType;
import jakarta.persistence.Column;
import jakarta.persistence.Convert;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import org.hibernate.type.NumericBooleanConverter;

/** 선생님별 알림 설정. 저장한 적이 없으면 기본값을 쓴다 */
@Entity
@Table(name = "push_preference")
public class PushPreference {

    @Id
    @Column(name = "member_id")
    private Long memberId;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "question_on", nullable = false)
    private boolean questionOn = true;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "submission_on", nullable = false)
    private boolean submissionOn = true;

    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "signup_on", nullable = false)
    private boolean signupOn = false;

    /** 잠금 화면에 학생 이름과 제목까지 보일지. 다른 사람이 볼 수 있으므로 기본은 숨김 */
    @Convert(converter = NumericBooleanConverter.class)
    @Column(name = "show_detail", nullable = false)
    private boolean showDetail = false;

    protected PushPreference() {
    }

    public PushPreference(Long memberId) {
        this.memberId = memberId;
    }

    public void update(boolean questionOn, boolean submissionOn, boolean signupOn, boolean showDetail) {
        this.questionOn = questionOn;
        this.submissionOn = submissionOn;
        this.signupOn = signupOn;
        this.showDetail = showDetail;
    }

    /** 학생이 받는 알림은 휴대폰으로 보내지 않는다 */
    public boolean wants(NotificationType type) {
        return switch (type) {
            case QUESTION_CREATED -> questionOn;
            case SUBMISSION_RECEIVED -> submissionOn;
            case SIGNUP_REQUESTED -> signupOn;
            case FEEDBACK_CREATED, ANSWER_CREATED -> false;
        };
    }

    public boolean isQuestionOn() {
        return questionOn;
    }

    public boolean isSubmissionOn() {
        return submissionOn;
    }

    public boolean isSignupOn() {
        return signupOn;
    }

    public boolean isShowDetail() {
        return showDetail;
    }
}
