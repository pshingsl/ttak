package com.ttak.common.response;

import com.ttak.common.exception.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import java.util.ArrayList;
import java.util.List;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ApiResponseTest {

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    @Test
    @DisplayName("[API 1.3] 성공 응답은 data를 담고 error는 null이다")
    void okWrapsData() {
        ApiResponse<String> response = ApiResponse.ok("hello");

        assertThat(response.success()).isTrue();
        assertThat(response.data()).isEqualTo("hello");
        assertThat(response.error()).isNull();
    }

    @Test
    @DisplayName("[API 1.3] 돌려줄 데이터가 없는 성공 응답은 data도 null이다")
    void okWithoutData() {
        ApiResponse<Void> response = ApiResponse.ok();

        assertThat(response.success()).isTrue();
        assertThat(response.data()).isNull();
    }

    @Test
    @DisplayName("[API 1.3] 실패 응답은 에러 코드 이름과 메시지를 담고 fields는 null이다")
    void failHasCodeAndMessage() {
        ApiResponse<Void> response = ApiResponse.fail(ErrorCode.FORBIDDEN);

        assertThat(response.success()).isFalse();
        assertThat(response.data()).isNull();
        assertThat(response.error().code()).isEqualTo("FORBIDDEN");
        assertThat(response.error().message()).isEqualTo("권한이 없습니다");
        assertThat(response.error().fields()).isNull();
    }

    @Test
    @DisplayName("[API 1.3] 검증 실패 응답은 INVALID_INPUT 코드와 fields를 담는다")
    void invalidInputHasFields() {
        ApiResponse<Void> response = ApiResponse.invalidInput(
                List.of(new FieldErrorResponse("price", "100 이상이어야 합니다")));

        assertThat(response.success()).isFalse();
        assertThat(response.error().code()).isEqualTo("INVALID_INPUT");
        assertThat(response.error().fields()).hasSize(1);
    }

    @Test
    @DisplayName("[API 1.3] 검증 실패 응답의 fields는 넘겨준 리스트를 나중에 바꿔도 바뀌지 않는다")
    void failWithFieldsIsCopied() {
        List<FieldErrorResponse> fields = new ArrayList<>();
        fields.add(new FieldErrorResponse("price", "100 이상이어야 합니다"));

        ApiResponse<Void> response = ApiResponse.invalidInput(fields);
        fields.add(new FieldErrorResponse("quantity", "1 이상이어야 합니다"));

        assertThat(response.error().fields())
                .containsExactly(new FieldErrorResponse("price", "100 이상이어야 합니다"));
    }

    @Test
    @DisplayName("[API 1.3] 성공인데 error가 있는 응답은 만들 수 없다")
    void inconsistentResponseIsRejected() {
        assertThatThrownBy(() -> new ApiResponse<>(true, null, ErrorResponse.of(ErrorCode.FORBIDDEN)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new ApiResponse<>(false, null, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[API 1.3] 실패 응답에는 data를 담을 수 없다 (거절하면서 데이터를 보내지 않게)")
    void failureWithDataIsRejected() {
        assertThatThrownBy(() -> new ApiResponse<>(false, "판매자 정보", ErrorResponse.of(ErrorCode.FORBIDDEN)))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("[API 1.3] JSON에는 null인 data와 error도 빠지지 않고 나간다")
    void jsonKeepsNullFields() {
        JsonNode json = jsonMapper.readTree(jsonMapper.writeValueAsString(ApiResponse.fail(ErrorCode.FORBIDDEN)));

        assertThat(json.get("success").asBoolean()).isFalse();
        assertThat(json.has("data")).isTrue();
        assertThat(json.get("data").isNull()).isTrue();
        assertThat(json.get("error").get("code").asString()).isEqualTo("FORBIDDEN");
        assertThat(json.get("error").get("fields").isNull()).isTrue();
    }
}