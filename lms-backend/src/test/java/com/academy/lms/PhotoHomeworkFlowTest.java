package com.academy.lms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.academy.lms.TestBeans.InMemoryFileStorage;
import com.academy.lms.TestBeans.RecordingPushSender;
import com.academy.lms.notification.push.PushDtos.PushMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultMatcher;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * 사진 숙제의 전체 흐름: 계정 생성 → 반 → 숙제 → 업로드 URL → 업로드 → 제출 완료
 * → 선생님 알림 → 피드백 → 학생 알림, 그리고 다른 학생이 남의 제출을 볼 수 없는지까지 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Import(TestBeans.class)
class PhotoHomeworkFlowTest {

    private static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper objectMapper;

    @Autowired
    InMemoryFileStorage storage;

    @Autowired
    RecordingPushSender push;

    @Test
    void photoHomeworkFlow() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");

        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher1", "initialPassword", "teacher-pass-1",
                "name", "김선생", "email", "teacher1@example.com"), status().isCreated());
        Cookie teacher = login("teacher1", "teacher-pass-1");

        for (String id : List.of("student1", "student2")) {
            call(post("/api/members/students"), teacher, Map.of(
                    "loginId", id, "initialPassword", "student-pass-1", "name", id), status().isCreated());
        }

        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "중2 A반"),
                status().isCreated()).get("id").asLong();
        JsonNode enroll = call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("student1", "student2", "nobody")), status().isOk());
        assertThat(enroll.get("enrolledCount").asInt()).isEqualTo(2);
        assertThat(enroll.get("notFound").get(0).asText()).isEqualTo("nobody");

        LocalDateTime now = LocalDateTime.now(SEOUL).truncatedTo(ChronoUnit.SECONDS);
        long homeworkId = call(post("/api/classrooms/" + classroomId + "/homeworks"), teacher, Map.of(
                "title", "이차방정식 연습", "description", "교재 32~35쪽",
                "maxPhotos", 3,
                "publishAt", now.minusHours(1).toString(),
                "dueAt", now.plusDays(1).toString()), status().isCreated()).get("id").asLong();

        Cookie student1 = login("student1", "student-pass-1");
        Cookie student2 = login("student2", "student-pass-1");

        // 10MB 넘는 사진은 URL을 발급하지 않는다
        call(post("/api/homeworks/" + homeworkId + "/submission/upload-urls"), student1,
                Map.of("files", List.of(Map.of("contentType", "image/jpeg", "sizeBytes", 20_000_000))),
                status().isBadRequest());

        JsonNode urls = call(post("/api/homeworks/" + homeworkId + "/submission/upload-urls"), student1,
                Map.of("files", List.of(
                        Map.of("contentType", "image/jpeg", "sizeBytes", 1_000_000),
                        Map.of("contentType", "image/png", "sizeBytes", 2_000_000))),
                status().isOk());
        long submissionId = urls.get("submissionId").asLong();
        JsonNode uploads = urls.get("uploads");
        assertThat(uploads).hasSize(2);

        // 업로드 전에 완료를 누르면 거절된다
        call(post("/api/homeworks/" + homeworkId + "/submission/complete"), student1, null,
                status().isConflict());

        storage.simulateUpload(uploads.get(0).get("uploadUrl").asText(), 1_000_000, "image/jpeg");
        storage.simulateUpload(uploads.get(1).get("uploadUrl").asText(), 2_000_000, "image/png");
        JsonNode submitted = call(post("/api/homeworks/" + homeworkId + "/submission/complete"), student1, null,
                status().isOk());
        assertThat(submitted.get("status").asText()).isEqualTo("SUBMITTED");
        assertThat(submitted.get("files")).hasSize(2);

        // 다른 학생은 ID를 알아도 남의 제출을 볼 수 없다
        call(get("/api/submissions/" + submissionId), student2, null, status().isNotFound());
        call(get("/api/homeworks/" + homeworkId + "/submission"), student2, null, status().isNoContent());

        // 선생님: 제출 알림 1건, 제출 현황 2줄 (1명 제출, 1명 미제출)
        assertThat(unreadCount(teacher)).isEqualTo(1);
        JsonNode rows = call(get("/api/homeworks/" + homeworkId + "/submissions"), teacher, null, status().isOk());
        assertThat(rows).hasSize(2);

        call(put("/api/submissions/" + submissionId + "/feedback"), teacher,
                Map.of("content", "2번 풀이 과정이 좋아요. 3번은 근의 공식을 다시 확인해 보세요.", "score", 85),
                status().isOk());

        // 학생: 피드백 알림 1건, 제출은 REVIEWED 가 되어 더 이상 사진을 올릴 수 없다
        assertThat(unreadCount(student1)).isEqualTo(1);
        JsonNode mine = call(get("/api/homeworks/" + homeworkId + "/submission"), student1, null, status().isOk());
        assertThat(mine.get("status").asText()).isEqualTo("REVIEWED");
        assertThat(mine.get("feedback").get("content").asText()).contains("근의 공식");
        call(post("/api/homeworks/" + homeworkId + "/submission/upload-urls"), student1,
                Map.of("files", List.of(Map.of("contentType", "image/jpeg", "sizeBytes", 1000))),
                status().isConflict());

        // 질문과 답변
        long questionId = call(post("/api/classrooms/" + classroomId + "/questions"), student1,
                Map.of("title", "3번 질문", "content", "판별식이 음수면 어떻게 하나요?", "homeworkId", homeworkId),
                status().isCreated()).get("id").asLong();
        assertThat(unreadCount(teacher)).isEqualTo(2);
        call(get("/api/questions/" + questionId), student2, null, status().isNotFound());
        call(post("/api/questions/" + questionId + "/answers"), teacher,
                Map.of("content", "실근이 없다는 뜻이에요."), status().isCreated());
        JsonNode question = call(get("/api/questions/" + questionId), student1, null, status().isOk());
        assertThat(question.get("status").asText()).isEqualTo("ANSWERED");
        assertThat(question.get("answers")).hasSize(1);

        // 답변 확인 여부: 조회만으로는 남지 않고, 질문한 학생이 확인했다고 보낸 답변까지만 남는다
        String seen = "/api/questions/" + questionId + "/answers/seen";
        String questionList = "/api/classrooms/" + classroomId + "/questions";
        long firstAnswer = question.get("answers").get(0).get("id").asLong();
        assertThat(question.get("answers").get(0).get("seenTracked").asBoolean()).isTrue();
        assertThat(question.get("answers").get(0).get("seenAt").isNull()).isTrue();
        call(post("/api/questions/" + questionId + "/answers"), teacher,
                Map.of("content", "예시도 하나 더 볼게요."), status().isCreated());
        assertThat(call(get(questionList), teacher, null, status().isOk())
                .get("content").get(0).get("unseenAnswerCount").asInt()).isEqualTo(2);
        call(post(seen), student2, Map.of("lastAnswerId", firstAnswer), status().isNotFound());
        call(post(seen), teacher, Map.of("lastAnswerId", firstAnswer), status().isForbidden());
        call(post(seen), student1, Map.of("lastAnswerId", firstAnswer), status().isNoContent());
        JsonNode answers = call(get("/api/questions/" + questionId), teacher, null, status().isOk()).get("answers");
        String seenAt = answers.get(0).get("seenAt").asText();
        assertThat(answers.get(0).get("seenAt").isNull()).isFalse();
        assertThat(answers.get(1).get("seenAt").isNull()).isTrue();
        assertThat(call(get(questionList), teacher, null, status().isOk())
                .get("content").get(0).get("unseenAnswerCount").asInt()).isEqualTo(1);
        // 다시 봐도 처음 확인한 시각은 그대로다
        call(post(seen), student1, Map.of("lastAnswerId", firstAnswer), status().isNoContent());
        assertThat(call(get("/api/questions/" + questionId), teacher, null, status().isOk())
                .get("answers").get(0).get("seenAt").asText()).isEqualTo(seenAt);

        // 학생은 선생님 API를 쓸 수 없다
        call(post("/api/members/students"), student1, Map.of(
                "loginId", "hacker", "initialPassword", "student-pass-1", "name", "x"), status().isForbidden());
    }

    /**
     * 학생 회원가입 → 승인 대기 로그인 차단 → 강사 승인 → 대시보드 캐시 무효화 → 반 삭제 후 접근 차단
     */
    @Test
    void signupApprovalAndClassroomDelete() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher2", "initialPassword", "teacher-pass-2",
                "name", "이선생", "email", "teacher2@example.com"), status().isCreated());
        Cookie teacher = login("teacher2", "teacher-pass-2");
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "중3 B반"),
                status().isCreated()).get("id").asLong();

        // 로그인 전 화면: 반 목록과 가입 요청
        JsonNode publicList = call(get("/api/public/classrooms"), null, null, status().isOk());
        assertThat(publicList.findValuesAsText("name")).contains("중3 B반");
        Map<String, Object> form = Map.of("loginId", "newkid", "password", "newkid-pass-1",
                "classroomId", classroomId, "name", "박학생", "phone", "010-1234-5678");
        call(post("/api/auth/signup"), null, form, status().isCreated());
        call(post("/api/auth/signup"), null, form, status().isConflict());

        // 승인 전에는 로그인할 수 없고, 대기 중이라고 알려 준다
        JsonNode pendingLogin = call(post("/api/auth/login"), null,
                Map.of("loginId", "newkid", "password", "newkid-pass-1"), status().isForbidden());
        assertThat(pendingLogin.get("code").asText()).isEqualTo("SIGNUP_PENDING");

        // 강사: 대기 요청 확인 후 승인
        JsonNode requests = call(get("/api/signup-requests"), teacher, null, status().isOk());
        assertThat(requests).hasSize(1);
        assertThat(requests.get(0).get("phone").asText()).isEqualTo("01012345678");
        JsonNode teacherDashboard = call(get("/api/dashboard"), teacher, null, status().isOk());
        assertThat(teacherDashboard.get("pendingSignupCount").asLong()).isEqualTo(1);
        long requestId = requests.get(0).get("id").asLong();
        call(post("/api/signup-requests/" + requestId + "/approve"), teacher,
                Map.of("guardianConsentConfirmed", true), status().isOk());
        call(post("/api/signup-requests/" + requestId + "/reject"), teacher, null, status().isConflict());

        Cookie student = login("newkid", "newkid-pass-1");
        assertThat(call(get("/api/classrooms"), student, null, status().isOk())).hasSize(1);

        // 대시보드를 먼저 캐시에 올려 둔 뒤 숙제를 등록하면, 커밋 뒤 캐시가 지워져 바로 보여야 한다
        JsonNode before = call(get("/api/dashboard"), student, null, status().isOk());
        assertThat(before.get("upcomingHomeworks")).isEmpty();
        LocalDateTime now = LocalDateTime.now(SEOUL).truncatedTo(ChronoUnit.SECONDS);
        long homeworkId = call(post("/api/classrooms/" + classroomId + "/homeworks"), teacher, Map.of(
                "title", "함수 단원 평가", "maxPhotos", 2,
                "publishAt", now.minusMinutes(5).toString(),
                "dueAt", now.plusHours(3).toString()), status().isCreated()).get("id").asLong();
        JsonNode after = call(get("/api/dashboard"), student, null, status().isOk());
        assertThat(after.get("upcomingHomeworks")).hasSize(1);
        assertThat(after.get("upcomingHomeworks").get(0).get("myStatus").asText()).isEqualTo("NOT_SUBMITTED");
        call(get("/api/homeworks/" + homeworkId), student, null, status().isOk());

        // 반 삭제: 학생, 강사 모두 더 이상 들어갈 수 없고 가입 화면 목록에서도 빠진다
        call(delete("/api/classrooms/" + classroomId), student, null, status().isNotFound());
        call(delete("/api/classrooms/" + classroomId), teacher, null, status().isNoContent());
        assertThat(call(get("/api/classrooms"), student, null, status().isOk())).isEmpty();
        call(get("/api/homeworks/" + homeworkId), student, null, status().isNotFound());
        call(get("/api/classrooms/" + classroomId + "/homeworks"), teacher, null, status().isNotFound());
        JsonNode afterDelete = call(get("/api/public/classrooms"), null, null, status().isOk());
        assertThat(afterDelete.findValuesAsText("name")).doesNotContain("중3 B반");
    }

    /**
     * 가입 휴대폰 번호 → 학생 내 정보 수정 → 선생님 메모.
     * 학생은 자기 ID로도 선생님 메모에 접근할 수 없고, 다른 선생님은 남의 반 학생을 볼 수 없다.
     */
    @Test
    void studentProfileAndTeacherNote() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        for (String id : List.of("teacher3", "teacher4")) {
            call(post("/api/members/teachers"), admin, Map.of(
                    "loginId", id, "initialPassword", "teacher-pass-3",
                    "name", id, "email", id + "@example.com"), status().isCreated());
        }
        Cookie teacher = login("teacher3", "teacher-pass-3");
        Cookie otherTeacher = login("teacher4", "teacher-pass-3");
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "고1 C반"),
                status().isCreated()).get("id").asLong();

        // 휴대폰 번호 형식이 틀리면 가입 요청을 받지 않는다
        Map<String, Object> badPhone = Map.of("loginId", "kid3", "password", "kid3-pass-123",
                "classroomId", classroomId, "name", "최학생", "phone", "12345");
        call(post("/api/auth/signup"), null, badPhone, status().isBadRequest());
        Map<String, Object> form = Map.of("loginId", "kid3", "password", "kid3-pass-123",
                "classroomId", classroomId, "name", "최학생", "phone", "010 2222 3333");
        call(post("/api/auth/signup"), null, form, status().isCreated());
        long requestId = call(get("/api/signup-requests"), teacher, null, status().isOk()).get(0).get("id").asLong();
        call(post("/api/signup-requests/" + requestId + "/approve"), teacher, null, status().isOk());
        Cookie student = login("kid3", "kid3-pass-123");

        // 학생: 내 정보 보기와 휴대폰 번호 수정
        JsonNode profile = call(get("/api/me/profile"), student, null, status().isOk());
        assertThat(profile.get("phone").asText()).isEqualTo("01022223333");
        call(patch("/api/me/profile"), student, Map.of("phone", "010-4444-5555"), status().isOk());

        // 선생님: 반 학생 목록 → 학생 상세 → 메모 저장
        JsonNode rows = call(get("/api/classrooms/" + classroomId + "/students"), teacher, null, status().isOk());
        long studentId = rows.get(0).get("id").asLong();
        assertThat(rows.get(0).get("phone").asText()).isEqualTo("01044445555");
        JsonNode empty = call(get("/api/students/" + studentId), teacher, null, status().isOk());
        assertThat(empty.get("note").get("memo").isNull()).isTrue();
        call(put("/api/students/" + studentId + "/note"), teacher,
                Map.of("parentPhone", "02-123-4567", "memo", "목요일은 학교 보충으로 늦음"), status().isOk());
        JsonNode detail = call(get("/api/students/" + studentId), teacher, null, status().isOk());
        assertThat(detail.get("note").get("parentPhone").asText()).isEqualTo("021234567");
        assertThat(detail.get("note").get("memo").asText()).contains("보충");

        // 학생은 메모가 들어 있는 API에 들어올 수 없고, 내 정보 응답에도 메모가 없다
        call(get("/api/students/" + studentId), student, null, status().isForbidden());
        call(put("/api/students/" + studentId + "/note"), student, Map.of("memo", "x"), status().isForbidden());
        String profileJson = objectMapper.writeValueAsString(call(get("/api/me/profile"), student, null, status().isOk()));
        assertThat(profileJson).doesNotContain("보충").doesNotContain("021234567").doesNotContain("memo");
        String dashboardJson = objectMapper.writeValueAsString(call(get("/api/dashboard"), student, null, status().isOk()));
        assertThat(dashboardJson).doesNotContain("보충").doesNotContain("021234567");

        // 다른 선생님은 내 반 학생을 볼 수 없다
        call(get("/api/students/" + studentId), otherTeacher, null, status().isNotFound());
        call(put("/api/students/" + studentId + "/note"), otherTeacher, Map.of("memo", "x"), status().isNotFound());

        // 반을 삭제하면 그 반으로만 연결된 학생은 더 이상 볼 수 없다
        call(delete("/api/classrooms/" + classroomId), teacher, null, status().isNoContent());
        call(get("/api/students/" + studentId), teacher, null, status().isNotFound());
    }

    /** 사진은 숙제 하나에 20장까지. DTO 검증과 DB 제약(V9)을 함께 확인한다 */
    @Test
    void upToTwentyPhotos() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher20p", "initialPassword", "teacher-pass-1",
                "name", "teacher20p", "email", "teacher20p@example.com"), status().isCreated());
        Cookie teacher = login("teacher20p", "teacher-pass-1");
        call(post("/api/members/students"), teacher, Map.of(
                "loginId", "photo20", "initialPassword", "student-pass-1", "name", "photo20"), status().isCreated());
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "사진 20장 반"),
                status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("photo20")), status().isOk());

        LocalDateTime now = LocalDateTime.now(SEOUL).truncatedTo(ChronoUnit.SECONDS);
        String homeworks = "/api/classrooms/" + classroomId + "/homeworks";
        call(post(homeworks), teacher, Map.of("title", "21장", "maxPhotos", 21,
                "publishAt", now.minusHours(1).toString(), "dueAt", now.plusDays(1).toString()), status().isBadRequest());
        long homeworkId = call(post(homeworks), teacher, Map.of("title", "20장", "maxPhotos", 20,
                "publishAt", now.minusHours(1).toString(), "dueAt", now.plusDays(1).toString()),
                status().isCreated()).get("id").asLong();

        Cookie student = login("photo20", "student-pass-1");
        String submission = "/api/homeworks/" + homeworkId + "/submission";
        Map<String, Object> photo = Map.of("contentType", "image/jpeg", "sizeBytes", 1_000_000);
        call(post(submission + "/upload-urls"), student,
                Map.of("files", java.util.Collections.nCopies(21, photo)), status().isBadRequest());
        JsonNode uploads = call(post(submission + "/upload-urls"), student,
                Map.of("files", java.util.Collections.nCopies(20, photo)), status().isOk()).get("uploads");
        for (JsonNode upload : uploads) {
            storage.simulateUpload(upload.get("uploadUrl").asText(), 1_000_000, "image/jpeg");
        }
        assertThat(call(post(submission + "/complete"), student, null, status().isOk()).get("files")).hasSize(20);
    }

    /** 유튜브 강의 올리기, 학생 보기, 다른 반 학생 차단, 학생 내보내기 */
    @Test
    void lecturesAndRemovingStudent() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher5", "initialPassword", "teacher-pass-5",
                "name", "teacher5", "email", "teacher5@example.com"), status().isCreated());
        Cookie teacher = login("teacher5", "teacher-pass-5");
        for (String id : List.of("lec1", "lec2")) {
            call(post("/api/members/students"), teacher, Map.of(
                    "loginId", id, "initialPassword", "student-pass-1", "name", id), status().isCreated());
        }
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "고2 강의반"),
                status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("lec1")), status().isOk());
        Cookie inClass = login("lec1", "student-pass-1");
        Cookie notInClass = login("lec2", "student-pass-1");

        // 여러 형식의 유튜브 주소에서 같은 영상 ID를 꺼낸다
        String lectures = "/api/classrooms/" + classroomId + "/lectures";
        for (String url : List.of("https://youtu.be/dQw4w9WgXcQ?si=abc", "https://www.youtube.com/watch?v=dQw4w9WgXcQ&t=30s",
                "https://m.youtube.com/shorts/dQw4w9WgXcQ", "dQw4w9WgXcQ")) {
            JsonNode created = call(post(lectures), teacher, Map.of("title", "1강 이차방정식", "url", url), status().isCreated());
            assertThat(created.get("videoId").asText()).isEqualTo("dQw4w9WgXcQ");
        }
        // 유튜브가 아닌 주소, ID 길이가 틀린 주소는 받지 않는다
        for (String url : List.of("https://example.com/watch?v=dQw4w9WgXcQ", "https://youtu.be/short", "javascript:alert(1)")) {
            call(post(lectures), teacher, Map.of("title", "x", "url", url), status().isBadRequest());
        }

        // 반 학생은 보고, 다른 학생은 못 보고, 학생은 올릴 수 없다
        JsonNode list = call(get(lectures), inClass, null, status().isOk());
        assertThat(list).hasSize(4);
        long lectureId = list.get(0).get("id").asLong();
        call(get("/api/lectures/" + lectureId), inClass, null, status().isOk());
        call(get(lectures), notInClass, null, status().isNotFound());
        call(get("/api/lectures/" + lectureId), notInClass, null, status().isNotFound());
        call(post(lectures), inClass, Map.of("title", "x", "url", "dQw4w9WgXcQ"), status().isNotFound());
        call(delete("/api/lectures/" + lectureId), inClass, null, status().isNotFound());

        // 선생님은 고치고 지울 수 있다
        JsonNode updated = call(put("/api/lectures/" + lectureId), teacher,
                Map.of("title", "1강 다시 찍음", "url", "https://youtu.be/9bZkp7q19f0", "description", "  교재 12쪽  "),
                status().isOk());
        assertThat(updated.get("videoId").asText()).isEqualTo("9bZkp7q19f0");
        assertThat(updated.get("description").asText()).isEqualTo("교재 12쪽");
        assertThat(updated.get("classroomName").asText()).isEqualTo("고2 강의반");
        assertThat(call(get("/api/lectures/" + lectureId), inClass, null, status().isOk()).get("description").asText())
                .isEqualTo("교재 12쪽");
        call(delete("/api/lectures/" + lectureId), teacher, null, status().isNoContent());
        assertThat(call(get(lectures), inClass, null, status().isOk())).hasSize(3);

        // 학생 내보내기: 바로 이 반 강의를 볼 수 없다 (캐시도 비워졌는지 확인)
        long studentId = call(get("/api/classrooms/" + classroomId + "/students"), teacher, null, status().isOk())
                .get(0).get("id").asLong();
        call(delete("/api/classrooms/" + classroomId + "/students/" + studentId), inClass, null, status().isNotFound());
        call(delete("/api/classrooms/" + classroomId + "/students/" + studentId), teacher, null, status().isNoContent());
        call(get(lectures), inClass, null, status().isNotFound());
        assertThat(call(get("/api/classrooms"), inClass, null, status().isOk())).isEmpty();
        assertThat(call(get("/api/classrooms/" + classroomId + "/students"), teacher, null, status().isOk())).isEmpty();
        // 이미 나간 학생을 다시 내보내면 404, 다시 넣으면 다시 볼 수 있다
        call(delete("/api/classrooms/" + classroomId + "/students/" + studentId), teacher, null, status().isNotFound());
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("lec1")), status().isOk());
        call(get(lectures), inClass, null, status().isOk());
    }

    /** 새 반에 넣을 학생 고르기: 이미 있는 학생 제외, 검색, 내 다른 반으로 거르기, 남의 반 차단 */
    @Test
    void pickStudentsForNewClassroom() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        for (String id : List.of("teacher6", "teacher7")) {
            call(post("/api/members/teachers"), admin, Map.of(
                    "loginId", id, "initialPassword", "teacher-pass-6",
                    "name", id, "email", id + "@example.com"), status().isCreated());
        }
        Cookie teacher = login("teacher6", "teacher-pass-6");
        Cookie otherTeacher = login("teacher7", "teacher-pass-6");
        for (String[] s : List.of(new String[] {"pick1", "가나다"}, new String[] {"pick2", "라마바"}, new String[] {"pick3", "사아자"})) {
            call(post("/api/members/students"), teacher, Map.of(
                    "loginId", s[0], "initialPassword", "student-pass-1", "name", s[1]), status().isCreated());
        }
        long oldClass = call(post("/api/classrooms"), teacher, Map.of("name", "고3 기존반"), status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + oldClass + "/students"), teacher, Map.of("loginIds", List.of("pick1", "pick2")), status().isOk());
        long newClass = call(post("/api/classrooms"), teacher, Map.of("name", "고3 새반"), status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + newClass + "/students"), teacher, Map.of("loginIds", List.of("pick2")), status().isOk());
        String candidates = "/api/classrooms/" + newClass + "/candidates";

        // 이름 검색: 이미 새 반에 있는 pick2 는 나오지 않는다
        JsonNode byName = call(get(candidates + "?query=가나"), teacher, null, status().isOk());
        assertThat(byName.get("items")).hasSize(1);
        assertThat(byName.get("items").get(0).get("loginId").asText()).isEqualTo("pick1");
        assertThat(byName.get("items").get(0).get("myClassroomNames").get(0).asText()).isEqualTo("고3 기존반");
        JsonNode byId = call(get(candidates + "?query=PICK"), teacher, null, status().isOk());
        assertThat(byId.get("items").findValuesAsText("loginId")).contains("pick1", "pick3").doesNotContain("pick2");

        // 내 다른 반 학생만
        JsonNode fromOld = call(get(candidates + "?query=pick&from=" + oldClass), teacher, null, status().isOk());
        assertThat(fromOld.get("items").findValuesAsText("loginId")).containsExactly("pick1");

        // 학생, 다른 선생님은 볼 수 없고, 남의 반을 from 으로 넣어도 404
        Cookie student = login("pick1", "student-pass-1");
        call(get(candidates), student, null, status().isNotFound());
        call(get(candidates), otherTeacher, null, status().isNotFound());
        long othersClass = call(post("/api/classrooms"), otherTeacher, Map.of("name", "남의 반"), status().isCreated()).get("id").asLong();
        call(get(candidates + "?from=" + othersClass), teacher, null, status().isNotFound());
    }

    /**
     * 관리자 학생 기록 말소: 선생님은 못 하고, 확인 아이디가 맞아야 하며,
     * 지우면 계정, 제출, 사진, 질문, 알림, 메모가 모두 사라지고 다른 학생 기록은 그대로다.
     */
    @Test
    void adminErasesStudentRecords() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher8", "initialPassword", "teacher-pass-8",
                "name", "teacher8", "email", "teacher8@example.com"), status().isCreated());
        Cookie teacher = login("teacher8", "teacher-pass-8");
        for (String id : List.of("eraseme", "keepme")) {
            call(post("/api/members/students"), teacher, Map.of(
                    "loginId", id, "initialPassword", "student-pass-1", "name", id + "학생"), status().isCreated());
        }
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "말소 테스트반"),
                status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("eraseme", "keepme")), status().isOk());
        LocalDateTime now = LocalDateTime.now(SEOUL).truncatedTo(ChronoUnit.SECONDS);
        long homeworkId = call(post("/api/classrooms/" + classroomId + "/homeworks"), teacher, Map.of(
                "title", "말소 숙제", "maxPhotos", 2,
                "publishAt", now.minusHours(1).toString(),
                "dueAt", now.plusDays(1).toString()), status().isCreated()).get("id").asLong();

        // 두 학생 모두 사진 제출, 지울 학생은 질문과 선생님 메모도 있다
        Map<String, String> uploadUrlOf = new java.util.HashMap<>();
        for (String id : List.of("eraseme", "keepme")) {
            Cookie s = login(id, "student-pass-1");
            JsonNode urls = call(post("/api/homeworks/" + homeworkId + "/submission/upload-urls"), s,
                    Map.of("files", List.of(Map.of("contentType", "image/jpeg", "sizeBytes", 1000))), status().isOk());
            String url = urls.get("uploads").get(0).get("uploadUrl").asText();
            storage.simulateUpload(url, 1000, "image/jpeg");
            call(post("/api/homeworks/" + homeworkId + "/submission/complete"), s, null, status().isOk());
            uploadUrlOf.put(id, url);
        }
        Cookie erased = login("eraseme", "student-pass-1");
        Cookie kept = login("keepme", "student-pass-1");
        long questionId = call(post("/api/classrooms/" + classroomId + "/questions"), erased,
                Map.of("title", "질문", "content", "모르겠어요"), status().isCreated()).get("id").asLong();
        call(post("/api/questions/" + questionId + "/answers"), teacher, Map.of("content", "다시 봐요"), status().isCreated());
        long erasedId = call(get("/api/classrooms/" + classroomId + "/students"), teacher, null, status().isOk())
                .findParents("loginId").stream().filter(n -> n.get("loginId").asText().equals("eraseme"))
                .findFirst().orElseThrow().get("id").asLong();
        call(put("/api/students/" + erasedId + "/note"), teacher, Map.of("memo", "메모"), status().isOk());
        assertThat(unreadCount(teacher)).isEqualTo(3); // 제출 2 + 질문 1

        // 선생님과 학생은 관리자 기능을 쓸 수 없다
        call(get("/api/admin/students"), teacher, null, status().isForbidden());
        call(delete("/api/admin/students/" + erasedId + "?confirm=eraseme"), teacher, null, status().isForbidden());
        call(delete("/api/admin/students/" + erasedId + "?confirm=eraseme"), erased, null, status().isForbidden());

        // 관리자 검색: 다니는 반 이름이 함께 나온다
        JsonNode found = call(get("/api/admin/students?query=ERASE"), admin, null, status().isOk());
        assertThat(found.get("items")).hasSize(1);
        assertThat(found.get("items").get(0).get("classroomNames").get(0).asText()).isEqualTo("말소 테스트반");

        // 확인 아이디가 없거나 틀리면 지우지 않는다. 학생이 아닌 계정은 지울 수 없다
        call(delete("/api/admin/students/" + erasedId), admin, null, status().isBadRequest());
        call(delete("/api/admin/students/" + erasedId + "?confirm=keepme"), admin, null, status().isBadRequest());
        long teacherId = call(get("/api/classrooms"), teacher, null, status().isOk()).get(0).get("teacherId").asLong();
        call(delete("/api/admin/students/" + teacherId + "?confirm=teacher8"), admin, null, status().isNotFound());

        JsonNode result = call(delete("/api/admin/students/" + erasedId + "?confirm=eraseme"), admin, null, status().isOk());
        assertThat(result.get("submissions").asInt()).isEqualTo(1);
        assertThat(result.get("photos").asInt()).isEqualTo(1);
        assertThat(result.get("questions").asInt()).isEqualTo(1);

        // 계정, 사진, 선생님 쪽 알림과 메모까지 사라졌다
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("loginId", "eraseme", "password", "student-pass-1"))))
                .andExpect(status().isUnauthorized());
        assertThat(storage.contains(uploadUrlOf.get("eraseme"))).isFalse();
        assertThat(unreadCount(teacher)).isEqualTo(1);
        call(get("/api/students/" + erasedId), teacher, null, status().isNotFound());
        call(get("/api/questions/" + questionId), teacher, null, status().isNotFound());
        JsonNode rows = call(get("/api/homeworks/" + homeworkId + "/submissions"), teacher, null, status().isOk());
        assertThat(rows).hasSize(1);
        assertThat(call(get("/api/admin/students?query=erase"), admin, null, status().isOk()).get("items")).isEmpty();
        call(delete("/api/admin/students/" + erasedId + "?confirm=eraseme"), admin, null, status().isNotFound());

        // 다른 학생 기록은 그대로다
        assertThat(storage.contains(uploadUrlOf.get("keepme"))).isTrue();
        assertThat(call(get("/api/homeworks/" + homeworkId + "/submission"), kept, null, status().isOk())
                .get("status").asText()).isEqualTo("SUBMITTED");
        assertThat(call(get("/api/classrooms/" + classroomId + "/students"), teacher, null, status().isOk())).hasSize(1);
    }

    /**
     * 강의를 볼 학생 고르기, 타임라인, 영상 시점 질문.
     * 고르지 않은 학생은 강의도, 그 강의 질문도 볼 수 없다. 강의를 지워도 질문은 남는다.
     */
    @Test
    void lectureAudienceTimelineAndQuestions() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher9", "initialPassword", "teacher-pass-9",
                "name", "teacher9", "email", "teacher9@example.com"), status().isCreated());
        Cookie teacher = login("teacher9", "teacher-pass-9");
        for (String id : List.of("lpick1", "lpick2", "lout9")) {
            call(post("/api/members/students"), teacher, Map.of(
                    "loginId", id, "initialPassword", "student-pass-1", "name", id), status().isCreated());
        }
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "고르기반"),
                status().isCreated()).get("id").asLong();
        long otherClassroomId = call(post("/api/classrooms"), teacher, Map.of("name", "다른반"),
                status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("lpick1", "lpick2")), status().isOk());
        call(post("/api/classrooms/" + otherClassroomId + "/students"), teacher,
                Map.of("loginIds", List.of("lout9")), status().isOk());
        Map<String, Long> ids = new java.util.HashMap<>();
        for (JsonNode row : call(get("/api/classrooms/" + classroomId + "/students"), teacher, null, status().isOk())) {
            ids.put(row.get("loginId").asText(), row.get("id").asLong());
        }
        long outsiderId = call(get("/api/classrooms/" + otherClassroomId + "/students"), teacher, null, status().isOk())
                .get(0).get("id").asLong();
        Cookie pick1 = login("lpick1", "student-pass-1");
        Cookie pick2 = login("lpick2", "student-pass-1");
        String lectures = "/api/classrooms/" + classroomId + "/lectures";

        // 고른 학생이 없거나, 다른 반 학생을 고르면 안 된다
        call(post(lectures), teacher, Map.of("title", "x", "url", "dQw4w9WgXcQ", "targetAll", false,
                "studentIds", List.of()), status().isBadRequest());
        call(post(lectures), teacher, Map.of("title", "x", "url", "dQw4w9WgXcQ", "targetAll", false,
                "studentIds", List.of(outsiderId)), status().isBadRequest());
        call(post(lectures), teacher, Map.of("title", "x", "url", "dQw4w9WgXcQ",
                "chapters", List.of(Map.of("seconds", -1, "title", "x"))), status().isBadRequest());

        // pick1 만 보는 강의 (타임라인은 순서가 섞여 와도 시간 순으로 저장), 반 전체 강의
        JsonNode picked = call(post(lectures), teacher, Map.of("title", "보충 강의", "url", "dQw4w9WgXcQ",
                "targetAll", false, "studentIds", List.of(ids.get("lpick1")),
                "chapters", List.of(Map.of("seconds", 200, "title", " 예제 1 "), Map.of("seconds", 0, "title", "도입"))),
                status().isCreated());
        long pickedId = picked.get("id").asLong();
        assertThat(picked.get("targetAll").asBoolean()).isFalse();
        assertThat(picked.get("studentIds").get(0).asLong()).isEqualTo(ids.get("lpick1"));
        assertThat(picked.get("chapters").get(0).get("title").asText()).isEqualTo("도입");
        assertThat(picked.get("chapters").get(1).get("seconds").asInt()).isEqualTo(200);
        assertThat(picked.get("chapters").get(1).get("title").asText()).isEqualTo("예제 1");
        long allId = call(post(lectures), teacher, Map.of("title", "전체 강의", "url", "9bZkp7q19f0"),
                status().isCreated()).get("id").asLong();

        // pick1 은 둘 다, pick2 는 전체 강의만 본다. 학생에게는 다른 학생 목록을 주지 않는다
        JsonNode forPick1 = call(get(lectures), pick1, null, status().isOk());
        assertThat(forPick1).hasSize(2);
        assertThat(forPick1.get(0).get("studentIds")).isEmpty();
        assertThat(forPick1.get(0).get("chapters")).hasSize(2);
        assertThat(call(get(lectures), pick2, null, status().isOk())).hasSize(1);
        call(get("/api/lectures/" + pickedId), pick2, null, status().isNotFound());
        assertThat(call(get(lectures), teacher, null, status().isOk())).hasSize(2);

        // 영상 시점 질문과 시점 없는 강의 질문
        String questions = "/api/classrooms/" + classroomId + "/questions";
        long timed = call(post(questions), pick1, Map.of("title", "3분 20초 질문", "content", "왜요?",
                "lectureId", pickedId, "videoSeconds", 200), status().isCreated()).get("id").asLong();
        call(post(questions), pick1, Map.of("title", "강의 전체 질문", "content", "숙제는요?",
                "lectureId", pickedId), status().isCreated());
        call(post(questions), pick1, Map.of("title", "앞부분", "content", "?",
                "lectureId", pickedId, "videoSeconds", 15), status().isCreated());
        // 볼 수 없는 강의, 다른 반 강의, 강의 없이 시점만 있는 질문은 안 된다
        call(post(questions), pick2, Map.of("title", "x", "content", "x", "lectureId", pickedId), status().isNotFound());
        call(post("/api/classrooms/" + otherClassroomId + "/questions"), login("lout9", "student-pass-1"),
                Map.of("title", "x", "content", "x", "lectureId", allId), status().isNotFound());
        call(post(questions), pick1, Map.of("title", "x", "content", "x", "videoSeconds", 10), status().isBadRequest());
        long pick2Question = call(post(questions), pick2, Map.of("title", "전체 강의 질문", "content", "x",
                "lectureId", allId, "videoSeconds", 5), status().isCreated()).get("id").asLong();

        // 강의 질문 목록: 영상 시점 순서, 시점 없는 질문은 뒤. 학생은 자기 질문만, 선생님은 전체
        JsonNode lectureQuestions = call(get("/api/lectures/" + pickedId + "/questions"), teacher, null, status().isOk());
        assertThat(lectureQuestions.findValuesAsText("title")).containsExactly("앞부분", "3분 20초 질문", "강의 전체 질문");
        assertThat(lectureQuestions.get(1).get("videoSeconds").asInt()).isEqualTo(200);
        assertThat(lectureQuestions.get(2).get("videoSeconds").isNull()).isTrue();
        assertThat(call(get("/api/lectures/" + allId + "/questions"), pick1, null, status().isOk())).isEmpty();
        assertThat(call(get("/api/lectures/" + allId + "/questions"), pick2, null, status().isOk())).hasSize(1);
        call(get("/api/lectures/" + pickedId + "/questions"), pick2, null, status().isNotFound());
        JsonNode detail = call(get("/api/questions/" + timed), teacher, null, status().isOk());
        assertThat(detail.get("lectureId").asLong()).isEqualTo(pickedId);
        assertThat(detail.get("lectureTitle").asText()).isEqualTo("보충 강의");
        assertThat(detail.get("videoSeconds").asInt()).isEqualTo(200);
        JsonNode notes = call(get("/api/notifications"), teacher, null, status().isOk()).get("content");
        assertThat(notes.findValuesAsText("message")).anyMatch(m -> m.contains("(영상 3:20)"));

        // 대상을 반 전체로 바꾸면 pick2 도 본다
        call(put("/api/lectures/" + pickedId), teacher, Map.of("title", "보충 강의", "url", "dQw4w9WgXcQ",
                "targetAll", true, "chapters", List.of()), status().isOk());
        JsonNode reopened = call(get("/api/lectures/" + pickedId), pick2, null, status().isOk());
        assertThat(reopened.get("chapters")).isEmpty();

        // 강의를 지워도 질문은 남고, 어느 강의였는지만 사라진다
        call(delete("/api/lectures/" + allId), teacher, null, status().isNoContent());
        JsonNode kept = call(get("/api/questions/" + pick2Question), pick2, null, status().isOk());
        assertThat(kept.get("lectureId").isNull()).isTrue();
        assertThat(kept.get("videoSeconds").isNull()).isTrue();
    }

    /** 강의 재생 중 화면 이탈 기록: 학생만 남기고 선생님만 본다. 강의나 학생을 지우면 함께 지워진다 */
    @Test
    void lectureLeaveCounts() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher10", "initialPassword", "teacher-pass-10",
                "name", "teacher10", "email", "teacher10@example.com"), status().isCreated());
        Cookie teacher = login("teacher10", "teacher-pass-10");
        for (String id : List.of("watch1", "watch2", "watch3")) {
            call(post("/api/members/students"), teacher, Map.of(
                    "loginId", id, "initialPassword", "student-pass-1", "name", id), status().isCreated());
        }
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "이탈반"),
                status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("watch1", "watch2", "watch3")), status().isOk());
        JsonNode students = call(get("/api/classrooms/" + classroomId + "/students"), teacher, null, status().isOk());
        long id1 = students.get(0).get("id").asLong();
        long id2 = students.get(1).get("id").asLong();
        long lectureId = call(post("/api/classrooms/" + classroomId + "/lectures"), teacher,
                Map.of("title", "1강", "url", "dQw4w9WgXcQ", "targetAll", false, "studentIds", List.of(id1, id2)),
                status().isCreated()).get("id").asLong();
        String watch = "/api/lectures/" + lectureId + "/watch";
        String watches = "/api/lectures/" + lectureId + "/watches";
        Cookie watch1 = login("watch1", "student-pass-1");

        call(post(watch), watch1, Map.of("event", "PLAY"), status().isNoContent());
        call(post(watch), watch1, Map.of("event", "LEAVE"), status().isNoContent());
        call(post(watch), watch1, Map.of("event", "LEAVE"), status().isNoContent());
        call(post(watch), watch1, Map.of(), status().isBadRequest());
        call(post(watch), login("watch3", "student-pass-1"), Map.of("event", "PLAY"), status().isNotFound());
        call(post(watch), teacher, Map.of("event", "PLAY"), status().isForbidden());
        // 기록은 담당 선생님만 본다: 본인도, 관리자도, 다른 선생님도 볼 수 없다
        call(get(watches), watch1, null, status().isForbidden());
        call(get(watches), admin, null, status().isForbidden());
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher11", "initialPassword", "teacher-pass-11",
                "name", "teacher11", "email", "teacher11@example.com"), status().isCreated());
        call(get(watches), login("teacher11", "teacher-pass-11"), null, status().isNotFound());

        // 강의를 볼 학생만 나오고, 아직 재생하지 않은 학생은 재생 시각이 비어 있다
        JsonNode rows = call(get(watches), teacher, null, status().isOk());
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get("leaveCount").asInt()).isEqualTo(2);
        assertThat(rows.get(0).get("lastPlayedAt").isNull()).isFalse();
        assertThat(rows.get(0).get("lastLeftAt").isNull()).isFalse();
        assertThat(rows.get(1).get("leaveCount").asInt()).isZero();
        assertThat(rows.get(1).get("lastPlayedAt").isNull()).isTrue();

        call(delete("/api/admin/students/" + id1 + "?confirm=watch1"), admin, null, status().isOk());
        assertThat(call(get(watches), teacher, null, status().isOk())).hasSize(1);
        // 머문 시간: 재생하지 않아도 쌓이고, 바로 또 보내면 실제로 흐른 시간만큼만 인정한다
        Cookie watch2 = login("watch2", "student-pass-1");
        call(post(watch), watch2, Map.of("event", "STAY"), status().isBadRequest());
        call(post(watch), watch2, Map.of("event", "STAY", "seconds", 601), status().isBadRequest());
        call(post(watch), watch2, Map.of("event", "STAY", "seconds", 60), status().isNoContent());
        call(post(watch), watch2, Map.of("event", "STAY", "seconds", 600), status().isNoContent());
        JsonNode stayed = call(get(watches), teacher, null, status().isOk()).get(0);
        assertThat(stayed.get("staySeconds").asInt()).isBetween(60, 90);
        assertThat(stayed.get("lastPlayedAt").isNull()).isTrue();
        // 재생 없이 이탈이 먼저 와도 기록된다
        call(post(watch), watch2, Map.of("event", "LEAVE"), status().isNoContent());
        assertThat(call(get(watches), teacher, null, status().isOk()).get(0).get("leaveCount").asInt()).isEqualTo(1);
        call(delete("/api/lectures/" + lectureId), teacher, null, status().isNoContent());
    }

    /** 질문 종류: 숙제를 고르지 않아도 숙제 질문을 할 수 있고, 고민사항도 남길 수 있다 */
    @Test
    void questionCategories() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        call(post("/api/members/teachers"), admin, Map.of(
                "loginId", "teacher12", "initialPassword", "teacher-pass-12",
                "name", "teacher12", "email", "teacher12@example.com"), status().isCreated());
        Cookie teacher = login("teacher12", "teacher-pass-12");
        for (String id : List.of("cat1", "cat2")) {
            call(post("/api/members/students"), teacher, Map.of(
                    "loginId", id, "initialPassword", "student-pass-1", "name", id), status().isCreated());
        }
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "질문반"),
                status().isCreated()).get("id").asLong();
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("cat1", "cat2")), status().isOk());
        LocalDateTime now = LocalDateTime.now(SEOUL).truncatedTo(ChronoUnit.SECONDS);
        long homeworkId = call(post("/api/classrooms/" + classroomId + "/homeworks"), teacher, Map.of(
                "title", "숙제", "maxPhotos", 1, "publishAt", now.minusHours(1).toString(),
                "dueAt", now.plusDays(1).toString()), status().isCreated()).get("id").asLong();
        Cookie student = login("cat1", "student-pass-1");
        String questions = "/api/classrooms/" + classroomId + "/questions";

        assertThat(call(post(questions), student, Map.of("title", "a", "content", "a"), status().isCreated())
                .get("category").asText()).isEqualTo("GENERAL");
        assertThat(call(post(questions), student, Map.of("title", "b", "content", "b", "homeworkId", homeworkId),
                status().isCreated()).get("category").asText()).isEqualTo("HOMEWORK");
        assertThat(call(post(questions), student, Map.of("title", "c", "content", "c", "category", "HOMEWORK"),
                status().isCreated()).get("homeworkId").isNull()).isTrue();
        long concernId = call(post(questions), student, Map.of("title", "d", "content", "d", "category", "CONCERN"),
                status().isCreated()).get("id").asLong();
        call(post(questions), student, Map.of("title", "e", "content", "e", "category", "CONCERN",
                "homeworkId", homeworkId), status().isBadRequest());

        JsonNode list = call(get(questions), teacher, null, status().isOk()).get("content");
        assertThat(list.findValuesAsText("category"))
                .containsExactlyInAnyOrder("GENERAL", "HOMEWORK", "HOMEWORK", "CONCERN");
        assertThat(call(get("/api/notifications"), teacher, null, status().isOk()).get("content")
                .findValuesAsText("message")).anyMatch(m -> m.contains("고민을 올렸습니다: d"));
        // 같은 반 친구에게는 보이지 않는다
        Cookie friend = login("cat2", "student-pass-1");
        assertThat(call(get(questions), friend, null, status().isOk()).get("content")).isEmpty();
        call(get("/api/questions/" + concernId), friend, null, status().isNotFound());
    }

    /** 이름 바꾸기: 담당 선생님과 관리자만. 캐시에 남은 예전 이름도 바로 바뀐다 */
    @Test
    void renameClassroomAndStudent() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        for (String id : List.of("teacher13", "teacher14")) {
            call(post("/api/members/teachers"), admin, Map.of(
                    "loginId", id, "initialPassword", "teacher-pass-13",
                    "name", id, "email", id + "@example.com"), status().isCreated());
        }
        Cookie teacher = login("teacher13", "teacher-pass-13");
        Cookie other = login("teacher14", "teacher-pass-13");
        long studentId = call(post("/api/members/students"), teacher, Map.of(
                "loginId", "rename1", "initialPassword", "student-pass-1", "name", "옛이름"),
                status().isCreated()).get("id").asLong();
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "옛반"),
                status().isCreated()).get("id").asLong();
        String classroomUrl = "/api/classrooms/" + classroomId;
        String studentUrl = "/api/members/students/" + studentId;

        // 아직 내 반 학생이 아니면 바꿀 수 없다
        call(patch(studentUrl), teacher, Map.of("name", "x"), status().isNotFound());
        call(post(classroomUrl + "/students"), teacher, Map.of("loginIds", List.of("rename1")), status().isOk());
        LocalDateTime now = LocalDateTime.now(SEOUL).truncatedTo(ChronoUnit.SECONDS);
        call(post(classroomUrl + "/homeworks"), teacher, Map.of(
                "title", "숙제", "maxPhotos", 1, "publishAt", now.minusHours(1).toString(),
                "dueAt", now.plusDays(1).toString()), status().isCreated());

        // 캐시를 먼저 채워 둔다
        Cookie student = login("rename1", "student-pass-1");
        JsonNode before = call(get("/api/dashboard"), student, null, status().isOk());
        assertThat(before.get("me").get("name").asText()).isEqualTo("옛이름");
        call(get("/api/public/classrooms"), null, null, status().isOk());
        call(get(classroomUrl + "/homeworks"), student, null, status().isOk());

        // 학생 본인과 다른 선생님은 바꿀 수 없다
        call(patch(studentUrl), student, Map.of("name", "x"), status().isForbidden());
        call(patch(classroomUrl), student, Map.of("name", "x"), status().isNotFound());
        call(patch(studentUrl), other, Map.of("name", "x"), status().isNotFound());
        call(patch(classroomUrl), other, Map.of("name", "x"), status().isNotFound());
        // 빈 이름, 너무 긴 이름
        call(patch(studentUrl), teacher, Map.of("name", "  "), status().isBadRequest());
        call(patch(studentUrl), teacher, Map.of("name", "가".repeat(51)), status().isBadRequest());
        call(patch(classroomUrl), teacher, Map.of("name", ""), status().isBadRequest());

        assertThat(call(patch(studentUrl), teacher, Map.of("name", " 새이름 "), status().isOk())
                .get("name").asText()).isEqualTo("새이름");
        assertThat(call(patch(classroomUrl), teacher, Map.of("name", " 새반 "), status().isOk())
                .get("name").asText()).isEqualTo("새반");
        JsonNode after = call(get("/api/dashboard"), student, null, status().isOk());
        assertThat(after.get("me").get("name").asText()).isEqualTo("새이름");
        assertThat(after.get("upcomingHomeworks").get(0).get("homework").get("classroomName").asText()).isEqualTo("새반");
        assertThat(call(get("/api/public/classrooms"), null, null, status().isOk()).findValuesAsText("name"))
                .contains("새반").doesNotContain("옛반");
        assertThat(call(get(classroomUrl + "/homeworks"), student, null, status().isOk())
                .findValuesAsText("classroomName")).containsOnly("새반");
        assertThat(call(get(classroomUrl + "/students"), teacher, null, status().isOk())
                .get(0).get("name").asText()).isEqualTo("새이름");

        // 관리자는 모든 반과 학생. 선생님 계정은 학생 이름 바꾸기로 건드릴 수 없다
        call(patch(studentUrl), admin, Map.of("name", "관리자가바꿈"), status().isOk());
        call(patch(classroomUrl), admin, Map.of("name", "관리자반"), status().isOk());
        JsonNode teachers = call(get("/api/members/teachers"), admin, null, status().isOk());
        assertThat(teachers.findValuesAsText("loginId")).contains("teacher13", "teacher14")
                .doesNotContain("admin", "rename1");
        long teacherId = -1;
        for (JsonNode row : teachers) {
            if (row.get("loginId").asText().equals("teacher13")) {
                teacherId = row.get("id").asLong();
            }
        }
        call(patch("/api/members/students/" + teacherId), admin, Map.of("name", "x"), status().isNotFound());

        // 선생님 목록과 추가는 관리자만
        call(get("/api/members/teachers"), teacher, null, status().isForbidden());
        call(post("/api/members/teachers"), teacher, Map.of(
                "loginId", "teacher15", "initialPassword", "teacher-pass-13",
                "name", "x", "email", "x@example.com"), status().isForbidden());
    }

    /** 휴대폰 알림: 기기 등록, 종류별 켜고 끄기, 이름 숨김, 로그아웃한 기기와 사라진 기기 */
    @Test
    void phonePushForTeacher() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        for (String id : List.of("teacherpush", "teacherpush2")) {
            call(post("/api/members/teachers"), admin, Map.of("loginId", id, "initialPassword", "teacher-pass-1",
                    "name", id, "email", id + "@example.com"), status().isCreated());
        }
        Cookie teacher = login("teacherpush", "teacher-pass-1");
        Cookie other = login("teacherpush2", "teacher-pass-1");
        call(post("/api/members/students"), teacher, Map.of(
                "loginId", "pushkid", "initialPassword", "student-pass-1", "name", "홍길동"), status().isCreated());
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "푸시반"), status().isCreated())
                .get("id").asLong();
        call(post("/api/classrooms/" + classroomId + "/students"), teacher, Map.of("loginIds", List.of("pushkid")),
                status().isOk());
        Cookie student = login("pushkid", "student-pass-1");

        // 선생님만 쓴다. 기본값은 질문과 제출만 켜짐, 이름 숨김
        call(get("/api/push/settings"), student, null, status().isForbidden());
        JsonNode settings = call(get("/api/push/settings"), teacher, null, status().isOk());
        assertThat(settings.get("publicKey").asText()).hasSize(87);
        assertThat(settings.get("questionOn").asBoolean()).isTrue();
        assertThat(settings.get("submissionOn").asBoolean()).isTrue();
        assertThat(settings.get("signupOn").asBoolean()).isFalse();
        assertThat(settings.get("showDetail").asBoolean()).isFalse();
        assertThat(call(get("/api/push/settings"), other, null, status().isOk()).get("publicKey"))
                .isEqualTo(settings.get("publicKey"));

        // 푸시 서버가 아닌 주소와 잘못된 키는 받지 않는다
        String key = "BCVxsr7N_eNgVRqvHtD0zTZsEc6-VV-JvLexhqUzORcxaOzi6-AYWXvTBHm4bjyPjs7Vd8pZGH6SRpkNtoIAiw4";
        String auth = "BTBZMqHH6r4Tts7J_aSIgg";
        for (String bad : List.of("http://web.push.apple.com/a", "https://127.0.0.1/a", "https://evil.com/.push.apple.com",
                "https://web.push.apple.com.evil.com/a", "https://web.push.apple.com:8080/a")) {
            call(post("/api/push/devices"), teacher, Map.of("endpoint", bad, "p256dh", key, "auth", auth),
                    status().isBadRequest());
        }
        String phone = "https://web.push.apple.com/phone-1";
        call(post("/api/push/devices"), teacher, Map.of("endpoint", phone, "p256dh", key.replace("iw4", "iw8"),
                "auth", auth), status().isBadRequest());

        // 두 번 켜도 알림은 한 번만 온다
        for (int i = 0; i < 2; i++) {
            call(post("/api/push/devices"), teacher, Map.of("endpoint", phone, "p256dh", key, "auth", auth),
                    status().isNoContent());
        }
        assertThat(call(post("/api/push/devices/status"), teacher, Map.of("endpoint", phone), status().isOk())
                .get("registered").asBoolean()).isTrue();
        assertThat(call(post("/api/push/devices/status"), other, Map.of("endpoint", phone), status().isOk())
                .get("registered").asBoolean()).isFalse();
        call(post("/api/push/devices/test"), other, Map.of("endpoint", phone), status().isNotFound());
        call(post("/api/push/devices/remove"), other, Map.of("endpoint", phone), status().isNoContent());

        String questions = "/api/classrooms/" + classroomId + "/questions";
        long first = call(post(questions), student, Map.of("title", "비밀 고민", "content", "x", "category", "CONCERN"),
                status().isCreated()).get("id").asLong();
        await().atMost(Duration.ofSeconds(5)).until(() -> push.to(phone).size() == 1);
        PushMessage hidden = push.to(phone).get(0);
        assertThat(hidden.body()).isEqualTo("새 질문이 올라왔어요.");
        assertThat(hidden.url()).startsWith("/questions/" + first + "?n=");

        // 답변은 학생에게 가는 알림이라 선생님 휴대폰으로 오지 않는다. 이름 표시를 켜면 내용이 보인다
        call(post("/api/questions/" + first + "/answers"), teacher, Map.of("content", "힘내요"), status().isCreated());
        call(put("/api/push/settings"), teacher, Map.of("questionOn", true, "submissionOn", false, "signupOn", false,
                "showDetail", true), status().isOk());
        call(post(questions), student, Map.of("title", "둘째", "content", "x"), status().isCreated());
        await().atMost(Duration.ofSeconds(5)).until(() -> push.to(phone).size() == 2);
        assertThat(push.to(phone).get(1).body()).contains("홍길동").contains("둘째");

        // 숙제 제출: 끄면 오지 않고, 켜면 온다
        LocalDateTime now = LocalDateTime.now(SEOUL).truncatedTo(ChronoUnit.SECONDS);
        long homeworkId = call(post("/api/classrooms/" + classroomId + "/homeworks"), teacher, Map.of(
                "title", "푸시 숙제", "maxPhotos", 3, "publishAt", now.minusHours(1).toString(),
                "dueAt", now.plusDays(1).toString()), status().isCreated()).get("id").asLong();
        submitPhoto(homeworkId, student);
        call(put("/api/push/settings"), teacher, Map.of("questionOn", false, "submissionOn", true, "signupOn", false,
                "showDetail", false), status().isOk());
        call(post(questions), student, Map.of("title", "셋째", "content", "x"), status().isCreated());
        Thread.sleep(500);
        assertThat(push.to(phone)).hasSize(2);
        submitPhoto(homeworkId, student);
        await().atMost(Duration.ofSeconds(5)).until(() -> push.to(phone).size() == 3);
        assertThat(push.to(phone).get(2).url()).startsWith("/submissions/");

        // 기기에서 앱을 지우면 등록도 사라지고, 학생의 제출에는 영향이 없다
        push.gone.add(phone);
        submitPhoto(homeworkId, student);
        await().atMost(Duration.ofSeconds(5)).until(() -> !call(post("/api/push/devices/status"), teacher,
                Map.of("endpoint", phone), status().isOk()).get("registered").asBoolean());
    }

    private void submitPhoto(long homeworkId, Cookie student) throws Exception {
        String submission = "/api/homeworks/" + homeworkId + "/submission";
        String uploadUrl = call(post(submission + "/upload-urls"), student, Map.of("files",
                List.of(Map.of("contentType", "image/jpeg", "sizeBytes", 1000))), status().isOk())
                .get("uploads").get(0).get("uploadUrl").asText();
        storage.simulateUpload(uploadUrl, 1000, "image/jpeg");
        call(post(submission + "/complete"), student, null, status().isOk());
    }

    /** 비밀번호를 잊은 학생: 담당 선생님이나 관리자가 초기화하고, 학생이 로그인해서 바꾼다 */
    @Test
    void resetStudentPassword() throws Exception {
        Cookie admin = login("admin", "admin-pass-1234");
        for (String id : List.of("teacher16", "teacher17")) {
            call(post("/api/members/teachers"), admin, Map.of(
                    "loginId", id, "initialPassword", "teacher-pass-16",
                    "name", id, "email", id + "@example.com"), status().isCreated());
        }
        Cookie teacher = login("teacher16", "teacher-pass-16");
        Cookie other = login("teacher17", "teacher-pass-16");
        long studentId = call(post("/api/members/students"), teacher, Map.of(
                "loginId", "forgot1", "initialPassword", "forgotten-pass", "name", "forgot1"),
                status().isCreated()).get("id").asLong();
        long classroomId = call(post("/api/classrooms"), teacher, Map.of("name", "초기화반"),
                status().isCreated()).get("id").asLong();
        String reset = "/api/members/students/" + studentId + "/password-reset";

        // 내 반 학생이 아니거나, 학생 본인이거나, 로그인하지 않았으면 초기화할 수 없다
        call(post(reset), teacher, null, status().isNotFound());
        call(post("/api/classrooms/" + classroomId + "/students"), teacher,
                Map.of("loginIds", List.of("forgot1")), status().isOk());
        call(post(reset), other, null, status().isNotFound());
        call(post(reset), login("forgot1", "forgotten-pass"), null, status().isForbidden());
        call(post(reset), null, null, status().isUnauthorized());

        assertThat(call(post(reset), teacher, null, status().isOk()).get("password").asText()).isEqualTo("a1234567");
        call(post("/api/auth/login"), null, Map.of("loginId", "forgot1", "password", "forgotten-pass"),
                status().isUnauthorized());

        // 학생이 초기 비밀번호로 로그인해서 새 비밀번호로 바꾼다. 바꿀 때까지 안내 표시(passwordReset)가 켜져 있다
        Cookie student = login("forgot1", "a1234567");
        assertThat(passwordReset(student)).isTrue();
        call(patch("/api/auth/password"), student,
                Map.of("currentPassword", "a1234567", "newPassword", "a1234567"), status().isBadRequest());
        assertThat(passwordReset(student)).isTrue();
        call(patch("/api/auth/password"), student,
                Map.of("currentPassword", "a1234567", "newPassword", "my-new-pass"), status().isNoContent());
        assertThat(passwordReset(student)).isFalse();
        login("forgot1", "my-new-pass");
        call(post("/api/auth/login"), null, Map.of("loginId", "forgot1", "password", "a1234567"),
                status().isUnauthorized());

        // 관리자는 모든 학생. 선생님 비밀번호는 이 기능으로 바꿀 수 없다
        call(post(reset), admin, null, status().isOk());
        assertThat(passwordReset(student)).isTrue();
        login("forgot1", "a1234567");
        long teacherId = call(get("/api/auth/me"), teacher, null, status().isOk()).get("id").asLong();
        call(post("/api/members/students/" + teacherId + "/password-reset"), admin, null, status().isNotFound());
    }

    private boolean passwordReset(Cookie member) throws Exception {
        return call(get("/api/dashboard"), member, null, status().isOk()).get("me").get("passwordReset").asBoolean();
    }

    @Test
    void requestsWithoutLoginAreRejected() throws Exception {
        mvc.perform(get("/api/classrooms")).andExpect(status().isUnauthorized());
        mvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("loginId", "admin", "password", "wrong"))))
                .andExpect(status().isUnauthorized());
    }

    private Cookie login(String loginId, String password) throws Exception {
        MvcResult result = mvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("loginId", loginId, "password", password))))
                .andExpect(status().isOk())
                .andReturn();
        String setCookie = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
        assertThat(setCookie).contains("HttpOnly").contains("SameSite=Strict");
        String pair = setCookie.substring(0, setCookie.indexOf(';'));
        return new Cookie(pair.substring(0, pair.indexOf('=')), pair.substring(pair.indexOf('=') + 1));
    }

    private long unreadCount(Cookie cookie) throws Exception {
        return call(get("/api/notifications/unread-count"), cookie, null, status().isOk()).get("count").asLong();
    }

    private JsonNode call(MockHttpServletRequestBuilder request, Cookie cookie, Object body, ResultMatcher expected)
            throws Exception {
        if (cookie != null) {
            request.cookie(cookie);
        }
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(objectMapper.writeValueAsString(body));
        }
        MvcResult result = mvc.perform(request).andExpect(expected).andReturn();
        String content = result.getResponse().getContentAsString(StandardCharsets.UTF_8);
        return content.isEmpty() ? objectMapper.nullNode() : objectMapper.readTree(content);
    }
}
