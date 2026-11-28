package com.academy.lms;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.academy.lms.TestBeans.InMemoryFileStorage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.http.Cookie;
import java.nio.charset.StandardCharsets;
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
