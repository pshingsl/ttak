package com.ttak.product.controller;

import com.jayway.jsonpath.JsonPath;
import com.ttak.IntegrationTest;
import com.ttak.admin.domain.Admin;
import com.ttak.admin.mapper.AdminMapper;
import com.ttak.auth.dto.SignupRequest;
import com.ttak.auth.service.SignupService;
import com.ttak.common.security.AuthUser;
import com.ttak.common.security.JwtProvider;
import com.ttak.common.security.UserType;
import com.ttak.seller.dto.SellerApplicationRequest;
import com.ttak.seller.service.SellerApplicationService;
import com.ttak.seller.service.SellerReviewService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;

import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.Map;

import static com.ttak.product.domain.ImageTypeTest.HTML;
import static com.ttak.product.domain.ImageTypeTest.PNG;
import static com.ttak.product.domain.ImageTypeTest.SVG;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 이미지 업로드와 내려주기를 Security, 판매자 확인, 저장소, DB까지 확인한다 (S-03 검증 5가지).
 * 올린 파일은 build/test-images에 남는다 (application-test.yml). DB 행은 @Transactional로 되돌린다.
 */
@IntegrationTest
@Transactional
class ProductImageControllerTest {

    @Autowired private WebApplicationContext context;
    @Autowired private SignupService signupService;
    @Autowired private SellerApplicationService sellerApplicationService;
    @Autowired private SellerReviewService sellerReviewService;
    @Autowired private AdminMapper adminMapper;
    @Autowired private JwtProvider jwtProvider;
    @Autowired private JdbcTemplate jdbcTemplate;

    private MockMvc mockMvc;
    private long sellerId;
    private String sellerToken;

    @BeforeEach
    void setUp() {
        mockMvc = MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();

        long memberId = signupService.signup(new SignupRequest("imageseller01", "Test1234!", "이미지판매자")).memberId();
        sellerToken = jwtProvider.createAccessToken(new AuthUser(memberId, UserType.MEMBER));
        sellerId = sellerApplicationService.apply(memberId, new SellerApplicationRequest("3333333333", "이미지공방",
                new SellerApplicationRequest.AccountRequest("004", "0000000000123", "홍길동"))).sellerId();

        Admin admin = Admin.create("imageadmin01", "$2a$10$fakehashfakehashfakehashfakehashfakehashfakehashfake",
                "이미지관리자", LocalDateTime.of(2026, 12, 8, 10, 0));
        adminMapper.insert(admin);
        sellerReviewService.approve(admin.getAdminId(), sellerId);
    }

    // =================================================================
    // 업로드
    // =================================================================

    @Test
    @DisplayName("[API 4.5-1] PNG를 올리면 201, 상품 없는 이미지 행이 생기고, 주소는 /images/products/... 이다")
    void uploadPng() throws Exception {
        String body = upload(file("photo.png", "image/png", PNG))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.data.imageId").isNumber())
                .andReturn().getResponse().getContentAsString();

        String imageUrl = JsonPath.read(body, "$.data.imageUrl");
        assertThat(imageUrl).matches("/images/products/\\d{4}/\\d{2}/[0-9a-f\\-]{36}\\.png");

        long imageId = ((Number) JsonPath.read(body, "$.data.imageId")).longValue();
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT seller_id, product_id, content_type, size_bytes FROM product_image WHERE product_image_id = ?",
                imageId);
        assertThat(((Number) row.get("seller_id")).longValue()).isEqualTo(sellerId);
        assertThat(row.get("product_id")).isNull();                // E-04: 업로드 직후에는 상품 없음
        assertThat(row.get("content_type")).isEqualTo("image/png");
        assertThat(((Number) row.get("size_bytes")).intValue()).isEqualTo(PNG.length);
    }

    @Test
    @DisplayName("[S-03 2번] SVG를 photo.png, image/png로 속여 보내도 400 IMAGE_TYPE_NOT_ALLOWED")
    void disguisedSvgIsRejected() throws Exception {
        upload(file("photo.png", "image/png", SVG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("IMAGE_TYPE_NOT_ALLOWED"));
    }

    @Test
    @DisplayName("[S-03 3번] HTML 파일은 400 IMAGE_TYPE_NOT_ALLOWED, DB에 아무것도 남지 않는다")
    void htmlIsRejected() throws Exception {
        upload(file("page.jpg", "image/jpeg", HTML)).andExpect(status().isBadRequest());

        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM product_image WHERE seller_id = ?", Integer.class, sellerId)).isZero();
    }

    @Test
    @DisplayName("[S-03 4번] 사용자가 보낸 파일 이름은 저장 경로 어디에도 쓰지 않는다")
    void clientFileNameIsIgnored() throws Exception {
        String body = upload(file("../../evil<script>.png", "image/png", PNG))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();

        assertThat((String) JsonPath.read(body, "$.data.imageUrl")).doesNotContain("evil", "..", "script");
    }

    @Test
    @DisplayName("[S-03 1번] 5MB를 넘으면 400 IMAGE_TOO_LARGE (Spring 설정이 아니라 서비스 검사로 확인)")
    void tooLargeIsRejected() throws Exception {
        // MockMvc는 실제 multipart를 해석하지 않아서 Spring의 max-file-size가 동작하지 않는다.
        // 그래서 이 테스트는 서비스의 두 번째 검사를 확인한다. 앞부분은 진짜 PNG라 형식 검사는 통과하는 파일
        byte[] big = Arrays.copyOf(PNG, 5 * 1024 * 1024 + 1);

        upload(file("big.png", "image/png", big))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value("IMAGE_TOO_LARGE"));
    }

    @Test
    @DisplayName("[API 4.5-1] file 칸이 없으면 400, fields에 file")
    void missingFileIsRejected() throws Exception {
        mockMvc.perform(multipart("/api/seller/product-images")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.fields[0].field").value("file"));
    }

    @Test
    @DisplayName("[A-01] 승인되지 않은 회원은 올릴 수 없다 (403 SELLER_NOT_APPROVED)")
    void notApprovedCannotUpload() throws Exception {
        long otherId = signupService.signup(new SignupRequest("notseller01", "Test1234!", "일반회원")).memberId();

        mockMvc.perform(multipart("/api/seller/product-images").file(file("photo.png", "image/png", PNG))
                        .header(HttpHeaders.AUTHORIZATION,
                                "Bearer " + jwtProvider.createAccessToken(new AuthUser(otherId, UserType.MEMBER))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.error.code").value("SELLER_NOT_APPROVED"));
    }

    // =================================================================
    // 보기
    // =================================================================

    @Test
    @DisplayName("[S-03 5번] 올린 이미지는 로그인 없이 볼 수 있고, Content-Type 고정·nosniff·CSP가 붙는다")
    void servedWithSecurityHeaders() throws Exception {
        String imageUrl = JsonPath.read(upload(file("photo.png", "image/png", PNG))
                .andReturn().getResponse().getContentAsString(), "$.data.imageUrl");

        mockMvc.perform(get(imageUrl))   // 토큰 없음
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/png"))
                .andExpect(content().bytes(PNG))
                .andExpect(header().string("X-Content-Type-Options", "nosniff"))
                .andExpect(header().string("Content-Security-Policy", "default-src 'none'"));
    }

    /*
     * 아래 세 테스트는 원래 하나(unknownOrMalformedIs404)였다.
     * 한 테스트에 세 경우를 넣었더니, 실패했을 때 어느 주소에서 실패했는지 줄 번호로 찾아야 했다.
     * 그리고 세 번째(../) 경우는 404가 아니라 400이 나왔다: 컨트롤러가 아니라 Spring Security 방화벽이 먼저 막기 때문.
     * 막는 곳이 다르면 결과도 다르므로, 경우마다 테스트를 나눴다.
     */

    @Test
    @DisplayName("[S-03 4번] 주소 모양은 맞지만 DB에 없는 이미지는 404")
    void unknownImageIs404() throws Exception {
        mockMvc.perform(get("/images/products/2026/12/00000000-0000-0000-0000-000000000000.png"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("[S-03 4번] 허용하지 않은 확장자(svg)는 주소가 컨트롤러에 맞지 않아 404")
    void disallowedExtensionIs404() throws Exception {
        mockMvc.perform(get("/images/products/2026/12/00000000-0000-0000-0000-000000000000.svg"))
                .andExpect(status().isNotFound());
    }

    @Test
    @DisplayName("[S-03 4번] ../ 가 들어간 주소는 Spring Security 방화벽이 입구에서 400으로 거부한다 (파일이 나가지 않음)")
    void pathTraversalIsRejectedByFirewall() throws Exception {
        String body = mockMvc.perform(get("/images/products/../../application.yml"))
                .andExpect(status().isBadRequest())
                .andReturn().getResponse().getContentAsString();

        // 핵심은 상태 코드가 아니라 "설정 파일 내용이 나가지 않았다"
        assertThat(body).doesNotContain("datasource", "jwt");
    }

    // =================================================================
    // 도우미
    // =================================================================

    private static MockMultipartFile file(String originalName, String contentType, byte[] bytes) {
        return new MockMultipartFile("file", originalName, contentType, bytes);
    }

    private ResultActions upload(MockMultipartFile file) throws Exception {
        return mockMvc.perform(multipart("/api/seller/product-images").file(file)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + sellerToken));
    }
}