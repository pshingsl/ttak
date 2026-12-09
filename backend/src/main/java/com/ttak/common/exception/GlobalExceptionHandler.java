package com.ttak.common.exception;

import com.ttak.common.response.ApiResponse;
import com.ttak.common.response.FieldErrorResponse;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.multipart.MultipartException;
import org.springframework.web.multipart.support.MissingServletRequestPartException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import org.springframework.security.core.AuthenticationException;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 모든 예외를 API 명세 1.3 형식의 응답으로 바꾸는 곳 (conventions.md 8장).
 *
 * 지키는 것
 * - 응답 메시지는 ErrorCode의 메시지만 쓴다. e.getMessage()는 detail이 들어 있어서 로그에만 쓴다.
 * - 사용자가 보낸 값은 응답에도 로그에도 남기지 않는다 (conventions.md 10장 L-2, L-5).
 * - 예상하지 못한 예외는 500 INTERNAL_ERROR만 돌려주고, 원인은 로그에만 남긴다 (api.md 1.4).
 */
@RestControllerAdvice
public class GlobalExceptionHandler {

    private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

    private static final String INVALID_FORMAT = "형식이 올바르지 않습니다";
    private static final String REQUIRED = "필수 값입니다";

    /**
     * DB 제약 이름 → 에러 코드 (conventions.md 18장).
     * 기능을 만들 때 추가한다. 예: uk_member_login_id → LOGIN_ID_DUPLICATED (#6)
     */
    private static final Map<String, ErrorCode> CONSTRAINT_ERROR_CODES = Map.of(
            // 회원가입: 중복 확인을 통과한 뒤 다른 사람이 먼저 같은 아이디로 가입한 경우 (API 4.1-1)
            "uk_member_login_id", ErrorCode.LOGIN_ID_DUPLICATED,
            // 판매자 신청: 같은 회원이 동시에 두 번 처음 신청한 경우 (API 4.3)
            "uk_seller_member", ErrorCode.SELLER_ALREADY_APPLIED,
            // 판매자 신청·재신청: 살아 있는 다른 판매자가 같은 사업자번호를 쓰는 경우 (API 4.3, E-02)
            "uk_seller_active_business_number", ErrorCode.BUSINESS_NUMBER_DUPLICATED,
            // 결제 승인: 다른 주문에 이미 쓴 Toss 결제 키로 승인을 요청 (api.md 4.8, uk_payment_pg_payment_key)
            "uk_payment_pg_payment_key", ErrorCode.PAYMENT_KEY_MISMATCH,
            // 수수료율 등록: 같은 카테고리·같은 시작 시각의 취소되지 않은 요율이 있음 (api.md 4.15, 동시 등록 포함)
            "uk_fee_rate_active", ErrorCode.FEE_RATE_START_DUPLICATED
    );

    /** MySQL 오류 메시지에서 제약 이름만 꺼낸다. 유니크, CHECK, 외래 키 순서. */
    private static final Pattern CONSTRAINT_NAME = Pattern.compile(
            "for key '(?:[^'.]+\\.)?([^']+)'|constraint '([^']+)'|CONSTRAINT `([^`]+)`",
            Pattern.CASE_INSENSITIVE);

    @ExceptionHandler(BusinessException.class)
    public ResponseEntity<ApiResponse<Void>> handleBusiness(BusinessException e, HttpServletRequest request) {
        ErrorCode code = e.getErrorCode();
        if (code.getStatus() >= 500) {
            log.warn("{} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        } else {
            log.info("{} {} -> {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        }
        return respond(code);
    }

    /**
     * 서비스가 찾은 입력값 문제 → 400 + fields (InvalidInputException).
     * BusinessException의 하위 클래스지만, Spring은 더 구체적인 타입의 핸들러를 먼저 고른다.
     * 그래서 위 handleBusiness가 아니라 여기로 온다 (fields가 붙는다).
     */
    @ExceptionHandler(InvalidInputException.class)
    public ResponseEntity<ApiResponse<Void>> handleInvalidInput(InvalidInputException e, HttpServletRequest request) {
        return invalidInput(List.of(new FieldErrorResponse(e.getField(), e.getReason())), request);
    }

    /** @Valid @RequestBody, @ModelAttribute 검증 실패. MethodArgumentNotValidException도 여기로 온다. */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<ApiResponse<Void>> handleBind(BindException e, HttpServletRequest request) {
        List<FieldErrorResponse> fields = e.getBindingResult().getFieldErrors().stream()
                .map(GlobalExceptionHandler::toFieldError)
                .toList();
        return invalidInput(fields, request);
    }

    /** @RequestParam, @PathVariable에 붙인 @Size, @Max 같은 검증 실패. */
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodValidation(HandlerMethodValidationException e,
                                                                    HttpServletRequest request) {
        List<FieldErrorResponse> fields = e.getParameterValidationResults().stream()
                .flatMap(result -> result.getResolvableErrors().stream()
                        .map(error -> error instanceof FieldError fieldError
                                ? toFieldError(fieldError)
                                : new FieldErrorResponse(result.getMethodParameter().getParameterName(), reasonOf(error))))
                .toList();
        return invalidInput(fields, request);
    }

    /** /items/abc처럼 숫자 자리에 글자가 온 경우. 들어온 값은 돌려주지 않는다. */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<ApiResponse<Void>> handleTypeMismatch(MethodArgumentTypeMismatchException e,
                                                                HttpServletRequest request) {
        return invalidInput(List.of(new FieldErrorResponse(e.getName(), INVALID_FORMAT)), request);
    }

    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingParameter(MissingServletRequestParameterException e,
                                                                    HttpServletRequest request) {
        return invalidInput(List.of(new FieldErrorResponse(e.getParameterName(), REQUIRED)), request);
    }

    /**
     * JSON 문법이 틀렸거나 타입이 맞지 않음 ({"price": "abc"}).
     * Jackson 메시지에는 보낸 값이 들어 있어서(from String "abc") 로그에도 예외 이름만 남긴다 (L-5).
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<ApiResponse<Void>> handleNotReadable(HttpMessageNotReadableException e,
                                                               HttpServletRequest request) {
        log.info("{} {} -> 요청 본문을 읽을 수 없음 ({})",
                request.getMethod(), request.getRequestURI(), e.getMostSpecificCause().getClass().getSimpleName());
        return respond(ErrorCode.INVALID_INPUT);
    }

    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<ApiResponse<Void>> handleNotFound(Exception e, HttpServletRequest request) {
        log.info("{} {} -> 없는 주소", request.getMethod(), request.getRequestURI());
        return respond(ErrorCode.NOT_FOUND);
    }

    /** 405에는 허용하는 메서드를 Allow 헤더로 알려준다 (HTTP 표준). */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<ApiResponse<Void>> handleMethodNotSupported(HttpRequestMethodNotSupportedException e,
                                                                      HttpServletRequest request) {
        log.info("{} {} -> 지원하지 않는 메서드", request.getMethod(), request.getRequestURI());
        HttpHeaders headers = new HttpHeaders();
        if (e.getSupportedHttpMethods() != null) {
            headers.setAllow(e.getSupportedHttpMethods());
        }
        return ResponseEntity.status(ErrorCode.METHOD_NOT_ALLOWED.getStatus())
                .headers(headers)
                .body(ApiResponse.fail(ErrorCode.METHOD_NOT_ALLOWED));
    }

    /** Security 필터에서 넘어온 인증 실패: 로그인하지 않았거나 토큰이 없음 (SecurityConfig). */
    @ExceptionHandler(AuthenticationException.class)
    public ResponseEntity<ApiResponse<Void>> handleAuthentication(AuthenticationException e,
                                                                  HttpServletRequest request) {
        log.info("{} {} -> 인증 필요", request.getMethod(), request.getRequestURI());
        return respond(ErrorCode.UNAUTHORIZED);
    }

    /**
     * Security 필터에서 넘어온 권한 없음 (SecurityConfig).
     * 메서드 보안(@PreAuthorize)은 쓰지 않는다. 쓰면 컨트롤러에서 난 이 예외를 여기서 먼저 잡아서,
     * 로그인하지 않은 사람에게도 401이 아니라 403이 나간다 (conventions.md 8장).
     */
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<ApiResponse<Void>> handleAccessDenied(AccessDeniedException e,
                                                                HttpServletRequest request) {
        log.info("{} {} -> 권한 없음", request.getMethod(), request.getRequestURI());
        return respond(ErrorCode.FORBIDDEN);
    }

    /**
     * DB 제약 위반. 원본 메시지에는 입력값이 들어 있어서
     * (Duplicate entry '0000000000' for key ...) 로그에 남기지 않고 제약 이름만 남긴다 (L-2).
     */
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<ApiResponse<Void>> handleDataIntegrity(DataIntegrityViolationException e,
                                                                 HttpServletRequest request) {
        String constraint = constraintName(e.getMostSpecificCause().getMessage());
        ErrorCode code = constraint == null ? null : CONSTRAINT_ERROR_CODES.get(constraint);
        if (code != null) {
            log.info("{} {} -> {} (제약 {})", request.getMethod(), request.getRequestURI(), code, constraint);
            return respond(code);
        }
        log.error("{} {} -> 처리하지 않은 DB 제약 위반: 제약={}, 예외={}",
                request.getMethod(), request.getRequestURI(), constraint, e.getClass().getSimpleName());
        return respond(ErrorCode.INTERNAL_ERROR);
    }

    /** 예상하지 못한 예외. 원인은 로그에만 남긴다. */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<ApiResponse<Void>> handleUnexpected(Exception e, HttpServletRequest request) {
        log.error("{} {} -> 처리하지 못한 예외", request.getMethod(), request.getRequestURI(), e);
        return respond(ErrorCode.INTERNAL_ERROR);
    }

    /**
     * 업로드 크기 초과 (S-03 1번). spring.servlet.multipart.max-file-size를 넘으면
     * 컨트롤러에 오기 전 요청을 읽는 단계에서 난다. 업로드 API가 이미지뿐이라 IMAGE_TOO_LARGE로 바꾼다.
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiResponse<Void>> handleMaxUploadSize(MaxUploadSizeExceededException e,
                                                                 HttpServletRequest request) {
        log.info("{} {} -> 업로드 크기 초과", request.getMethod(), request.getRequestURI());
        return respond(ErrorCode.IMAGE_TOO_LARGE);
    }

    /** multipart 요청에 file 부분이 없음. 어느 칸이 빠졌는지 fields로 알려준다 */
    @ExceptionHandler(MissingServletRequestPartException.class)
    public ResponseEntity<ApiResponse<Void>> handleMissingPart(MissingServletRequestPartException e,
                                                               HttpServletRequest request) {
        return invalidInput(List.of(new FieldErrorResponse(e.getRequestPartName(), "필수 값입니다")), request);
    }

    /** multipart가 아닌 요청을 multipart 주소로 보냄, 또는 깨진 multipart 본문 */
    @ExceptionHandler(MultipartException.class)
    public ResponseEntity<ApiResponse<Void>> handleMultipart(MultipartException e, HttpServletRequest request) {
        log.info("{} {} -> multipart 요청 오류", request.getMethod(), request.getRequestURI());
        return respond(ErrorCode.INVALID_INPUT);
    }

    static String constraintName(String message) {
        if (message == null) {
            return null;
        }
        Matcher matcher = CONSTRAINT_NAME.matcher(message);
        if (!matcher.find()) {
            return null;
        }
        for (int group = 1; group <= matcher.groupCount(); group++) {
            if (matcher.group(group) != null) {
                return matcher.group(group);
            }
        }
        return null;
    }

    /** 타입 변환 실패의 기본 메시지에는 보낸 값이 들어 있어서 고정 문장으로 바꾼다 (L-5). */
    private static FieldErrorResponse toFieldError(FieldError error) {
        String reason = error.isBindingFailure() ? INVALID_FORMAT : reasonOf(error);
        return new FieldErrorResponse(error.getField(), reason);
    }

    private static String reasonOf(MessageSourceResolvable error) {
        return Objects.requireNonNullElse(error.getDefaultMessage(), INVALID_FORMAT);
    }

    private ResponseEntity<ApiResponse<Void>> invalidInput(List<FieldErrorResponse> fields, HttpServletRequest request) {
        log.info("{} {} -> 입력값 검증 실패: {}", request.getMethod(), request.getRequestURI(),
                fields.stream().map(FieldErrorResponse::field).toList());
        return ResponseEntity.status(ErrorCode.INVALID_INPUT.getStatus()).body(ApiResponse.invalidInput(fields));
    }

    private ResponseEntity<ApiResponse<Void>> respond(ErrorCode code) {
        return ResponseEntity.status(code.getStatus()).body(ApiResponse.fail(code));
    }
}