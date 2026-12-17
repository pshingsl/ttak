package com.ttak.demo.mapper;

import com.ttak.demo.dto.DemoAccountRow;
import com.ttak.demo.dto.DemoMemberRow;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * 데모 데이터 만들기·초기화 SQL (FR-AUTH-07, ERD 0장 "데모 데이터 초기화"). SQL은 resources/mapper/demo/DemoDataMapper.xml.
 *
 * [다른 기능의 테이블을 직접 쓰는 이유] (#13 결정, conventions.md 18장 예외)
 * 데모 초기화는 회원·판매자·상품·주문·정산·지급 테이블을 외래 키 순서대로 한 트랜잭션에서 지워야 한다.
 * 기능마다 "데모 지우기" 메서드를 흩어 두면, 항상 데모 ID 조건이 붙었는지 한눈에 확인할 수 없다.
 * 그래서 이 매퍼 하나에 모으고, 모든 DELETE·UPDATE에 데모 회원·판매자·결제 ID 조건을 붙인다 (ERD 0장: 조건 없는 삭제 금지).
 * 실서비스로 바뀌면 이 기능(demo 패키지)을 통째로 지운다.
 *
 * ID 목록 인자는 비어 있으면 안 된다 (IN ()는 SQL 오류). 비었는지는 DemoDataWriter가 먼저 본다.
 */
@Mapper
public interface DemoDataMapper {

    // ----- 회원 -----

    Optional<DemoMemberRow> findMember(@Param("loginId") String loginId);

    void insertMember(@Param("loginId") String loginId, @Param("passwordHash") String passwordHash,
                      @Param("nickname") String nickname, @Param("now") LocalDateTime now);

    /** 비밀번호·닉네임·상태를 처음 값으로 (탈퇴했다면 되살림) */
    int restoreMember(@Param("memberId") long memberId, @Param("passwordHash") String passwordHash,
                      @Param("nickname") String nickname, @Param("now") LocalDateTime now);

    List<Long> findMemberIds(@Param("loginIds") List<String> loginIds);

    // ----- 판매자·계좌 -----

    Optional<Long> findSellerIdByMemberId(@Param("memberId") long memberId);

    List<Long> findSellerIds(@Param("memberIds") List<Long> memberIds);

    void insertSeller(@Param("memberId") long memberId, @Param("businessNumber") String businessNumber,
                      @Param("businessName") String businessName, @Param("now") LocalDateTime now);

    /** 승인 상태·보류 해제·상호를 처음 값으로 (관리자가 반려·보류했어도 되돌림) */
    int restoreSeller(@Param("sellerId") long sellerId, @Param("businessName") String businessName,
                      @Param("now") LocalDateTime now);

    Optional<DemoAccountRow> findActiveAccount(@Param("sellerId") long sellerId);

    /** 지금 계좌를 이전 계좌로 (행은 남긴다: 계좌 변경 이력과 같은 방식) */
    int deactivateAccounts(@Param("sellerId") long sellerId);

    void insertAccount(@Param("sellerId") long sellerId, @Param("bankCode") String bankCode,
                       @Param("accountNumberEnc") byte[] accountNumberEnc,
                       @Param("accountNumberMasked") String accountNumberMasked,
                       @Param("accountHolder") String accountHolder, @Param("now") LocalDateTime now);

    // ----- 기본 상품·이미지 -----

    /** 이 상품 ID의 주인 판매자. 없으면 빈 값 */
    Optional<Long> findProductSellerId(@Param("productId") long productId);

    /** 기본 상품을 고정 ID로 만든다 (AUTO_INCREMENT 칸에 값을 직접 넣음) */
    void insertProduct(@Param("productId") long productId, @Param("sellerId") long sellerId,
                       @Param("categoryId") long categoryId, @Param("name") String name, @Param("price") long price,
                       @Param("shippingFee") long shippingFee, @Param("now") LocalDateTime now);

    /** 이름·가격·카테고리·배송비·판매 상태를 처음 값으로. 데모 판매자의 상품일 때만 바뀐다 */
    int restoreProduct(@Param("productId") long productId, @Param("sellerId") long sellerId,
                       @Param("categoryId") long categoryId, @Param("name") String name, @Param("price") long price,
                       @Param("shippingFee") long shippingFee, @Param("now") LocalDateTime now);

    /** 이 저장 경로 이미지 행의 주인 판매자. 없으면 빈 값 */
    Optional<Long> findImageSellerId(@Param("storageKey") String storageKey);

    void insertImage(@Param("sellerId") long sellerId, @Param("storageKey") String storageKey,
                     @Param("sizeBytes") int sizeBytes, @Param("now") LocalDateTime now);

    /** 기본 상품에 붙은 다른 이미지를 떼어 낸다 (데모 판매자가 바꿔 단 이미지) */
    int detachOtherImages(@Param("productId") long productId, @Param("storageKey") String keepStorageKey);

    /** 기본 이미지를 기본 상품의 대표 이미지(순서 0)로 */
    int linkImage(@Param("storageKey") String storageKey, @Param("productId") long productId,
                  @Param("sellerId") long sellerId);

    // ----- 초기화: 지울 대상 찾기 -----

    /** 데모 회원이 결제했거나, 데모 판매자의 판매자별 주문이 들어 있는 결제 (ERD 0장: 결제 통째로) */
    List<Long> findPaymentIds(@Param("memberIds") List<Long> memberIds, @Param("sellerIds") List<Long> sellerIds);

    /**
     * 지울 결제에 엮인 "데모가 아닌 판매자"의 정산 항목 수 (#13 결정: 하나라도 있으면 초기화를 멈춤).
     * sellerIds가 비면 모든 판매자가 데모가 아니다
     */
    long countOtherSellerSettlementItems(@Param("paymentIds") List<Long> paymentIds,
                                         @Param("sellerIds") List<Long> sellerIds);

    /** 지울 데모 이미지의 저장 경로 (기본 이미지 제외). 커밋 뒤 파일을 지우려고 먼저 읽는다 */
    List<String> findImageKeysToDelete(@Param("sellerIds") List<Long> sellerIds,
                                       @Param("keepStorageKeys") List<String> keepStorageKeys);

    // ----- 초기화: 지우기 (외래 키 순서. 모두 데모 ID 조건) -----

    int deleteSettlementItems(@Param("sellerIds") List<Long> sellerIds);

    int deletePayoutAttempts(@Param("sellerIds") List<Long> sellerIds);

    int deletePayouts(@Param("sellerIds") List<Long> sellerIds);

    int deleteSettlements(@Param("sellerIds") List<Long> sellerIds);

    int deleteOrderItems(@Param("paymentIds") List<Long> paymentIds);

    int deleteSellerOrders(@Param("paymentIds") List<Long> paymentIds);

    int deletePayments(@Param("paymentIds") List<Long> paymentIds);

    /** 데모 회원의 장바구니 + 누구든 데모 판매자 상품을 담은 줄 */
    int deleteCartItems(@Param("memberIds") List<Long> memberIds, @Param("sellerIds") List<Long> sellerIds);

    /** 기본 이미지를 상품에서 떼어 낸다 (기본 상품이 아닌 상품에 붙어 있으면 그 상품을 지울 수 없어서) */
    int detachImages(@Param("sellerIds") List<Long> sellerIds, @Param("storageKeys") List<String> storageKeys);

    int deleteImages(@Param("sellerIds") List<Long> sellerIds, @Param("keepStorageKeys") List<String> keepStorageKeys);

    int deleteProducts(@Param("sellerIds") List<Long> sellerIds, @Param("keepProductIds") List<Long> keepProductIds);
}