package com.ttak.demo.service;

import com.ttak.common.crypto.AccountNumberCipher;
import com.ttak.common.demo.DemoProperties;
import com.ttak.demo.domain.DemoBaseProduct;
import com.ttak.demo.domain.DemoCatalog;
import com.ttak.demo.domain.DemoDataException;
import com.ttak.demo.dto.DemoAccountRow;
import com.ttak.demo.dto.DemoMemberRow;
import com.ttak.demo.dto.DemoResetResult;
import com.ttak.demo.mapper.DemoDataMapper;
import com.ttak.seller.domain.AccountNumber;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 데모 데이터를 DB에 쓰는 부분 (FR-AUTH-07, ERD 0장). 트랜잭션 하나로 묶는 일만 한다.
 * 파일(이미지) 저장·삭제와 로그는 DemoDataService가 트랜잭션 밖에서 한다 (파일은 롤백되지 않아서).
 *
 *  - ensureBaseState: 처음 상태를 맞춘다. 없으면 만들고, 바뀌었으면 되돌린다. 데모 활동(주문 등)은 건드리지 않는다
 *  - reset:           데모 활동을 지우고 ensureBaseState (매일 04:00)
 */
@Service
@RequiredArgsConstructor
public class DemoDataWriter {

    private final DemoDataMapper mapper;
    private final PasswordEncoder passwordEncoder;
    private final AccountNumberCipher cipher;
    private final DemoProperties demoProperties;
    private final DemoSeedProperties seedProperties;

    /**
     * 처음 상태 맞추기. 여러 번 불러도 결과가 같다.
     *
     * @param imageSizes 기본 이미지 저장 경로 → 파일 크기 (파일은 DemoDataService가 미리 저장해 둔다)
     */
    @Transactional
    public void ensureBaseState(Map<String, Integer> imageSizes, LocalDateTime now) {
        long sellerMemberId = 0;
        for (String loginId : demoProperties.loginIds()) {
            boolean seller = loginId.equalsIgnoreCase(seedProperties.sellerLoginId());
            long memberId = ensureMember(loginId, seller ? DemoCatalog.SELLER_NICKNAME : DemoCatalog.BUYER_NICKNAME, now);
            if (seller) {
                sellerMemberId = memberId;
            }
        }
        long sellerId = ensureSeller(sellerMemberId, now);
        ensureAccount(sellerId, now);
        for (DemoBaseProduct product : baseProducts()) {
            ensureProduct(sellerId, product, imageSizes.get(product.imageKey()), now);
        }
    }

    /**
     * 데모 활동을 지우고 처음 상태로 (ERD 0장).
     * 지울 결제에 데모가 아닌 판매자의 정산 항목이 하나라도 엮였으면 아무것도 지우지 않고 DemoDataException (#13 결정).
     * 지우는 순서는 외래 키를 따른다: 정산 항목 → 지급 시도 → 지급 → 정산 → 주문 상품 → 판매자별 주문 → 결제 → 장바구니 → 이미지 → 상품
     */
    @Transactional
    public DemoResetResult reset(Map<String, Integer> imageSizes, LocalDateTime now) {
        DemoResetResult result = wipeActivity();
        ensureBaseState(imageSizes, now);
        return result;
    }

    // =================================================================

    private DemoResetResult wipeActivity() {
        List<Long> memberIds = mapper.findMemberIds(demoProperties.loginIds());
        if (memberIds.isEmpty()) {
            return DemoResetResult.nothing();   // 데모 계정이 아직 없음 → 지울 것도 없음
        }
        List<Long> sellerIds = mapper.findSellerIds(memberIds);
        List<Long> paymentIds = mapper.findPaymentIds(memberIds, sellerIds);

        if (!paymentIds.isEmpty()) {
            long otherSellerItems = mapper.countOtherSellerSettlementItems(paymentIds, sellerIds);
            if (otherSellerItems > 0) {
                throw new DemoDataException("데모 결제에 데모가 아닌 판매자의 정산 항목이 " + otherSellerItems
                        + "개 엮여 있어 초기화하지 않습니다 (결제 " + paymentIds.size() + "건). 관리자가 확인해야 합니다");
            }
        }

        if (!sellerIds.isEmpty()) {
            mapper.deleteSettlementItems(sellerIds);
            mapper.deletePayoutAttempts(sellerIds);
            mapper.deletePayouts(sellerIds);
            mapper.deleteSettlements(sellerIds);
        }
        if (!paymentIds.isEmpty()) {
            mapper.deleteOrderItems(paymentIds);
            mapper.deleteSellerOrders(paymentIds);
            mapper.deletePayments(paymentIds);
        }
        mapper.deleteCartItems(memberIds, sellerIds);

        if (sellerIds.isEmpty()) {
            return new DemoResetResult(paymentIds.size(), 0, List.of());
        }
        List<String> baseKeys = baseProducts().stream().map(DemoBaseProduct::imageKey).toList();
        List<Long> baseIds = baseProducts().stream().map(DemoBaseProduct::productId).toList();
        List<String> imageKeys = mapper.findImageKeysToDelete(sellerIds, baseKeys);
        mapper.detachImages(sellerIds, baseKeys);
        mapper.deleteImages(sellerIds, baseKeys);
        int products = mapper.deleteProducts(sellerIds, baseIds);
        return new DemoResetResult(paymentIds.size(), products, imageKeys);
    }

    /** 회원이 없으면 만들고, 있으면 비밀번호·닉네임·상태가 처음과 같은지 보고 다르면 되돌린다 */
    private long ensureMember(String loginId, String nickname, LocalDateTime now) {
        Optional<DemoMemberRow> found = mapper.findMember(loginId);
        if (found.isEmpty()) {
            mapper.insertMember(loginId, passwordEncoder.encode(seedProperties.password()), nickname, now);
            return mapper.findMember(loginId).orElseThrow().memberId();
        }
        DemoMemberRow member = found.get();
        boolean same = "ACTIVE".equals(member.status()) && nickname.equals(member.nickname())
                && member.passwordHash() != null && passwordEncoder.matches(seedProperties.password(), member.passwordHash());
        if (!same) {
            mapper.restoreMember(member.memberId(), passwordEncoder.encode(seedProperties.password()), nickname, now);
        }
        return member.memberId();
    }

    private long ensureSeller(long memberId, LocalDateTime now) {
        Optional<Long> found = mapper.findSellerIdByMemberId(memberId);
        if (found.isEmpty()) {
            mapper.insertSeller(memberId, DemoCatalog.BUSINESS_NUMBER, DemoCatalog.BUSINESS_NAME, now);
            return mapper.findSellerIdByMemberId(memberId).orElseThrow();
        }
        mapper.restoreSeller(found.get(), DemoCatalog.BUSINESS_NAME, now);
        return found.get();
    }

    /**
     * 지금 계좌가 처음 계좌(은행·가린 번호·예금주)와 같으면 그대로, 다르면 이전 계좌로 돌리고 새로 넣는다.
     * 암호화는 이 서버의 키로 한다 (#13 결정: 키가 서버마다 달라 SQL 파일로는 넣을 수 없음)
     */
    private void ensureAccount(long sellerId, LocalDateTime now) {
        AccountNumber accountNumber = new AccountNumber(DemoCatalog.ACCOUNT_NUMBER);
        DemoAccountRow expected = new DemoAccountRow(DemoCatalog.BANK_CODE, accountNumber.masked(), DemoCatalog.ACCOUNT_HOLDER);
        Optional<DemoAccountRow> active = mapper.findActiveAccount(sellerId);
        if (active.isPresent() && active.get().equals(expected)) {
            return;
        }
        mapper.deactivateAccounts(sellerId);
        mapper.insertAccount(sellerId, expected.bankCode(), cipher.encrypt(accountNumber.value()),
                expected.accountNumberMasked(), expected.accountHolder(), now);
    }

    /**
     * 기본 상품과 그 대표 이미지를 처음 상태로.
     * 고정 ID를 다른 판매자가 쓰고 있으면 멈춘다 (데모 시드 없이 운영하던 DB에 설정만 켠 경우. 남의 상품을 바꾸지 않게)
     */
    private void ensureProduct(long sellerId, DemoBaseProduct product, Integer imageSize, LocalDateTime now) {
        Optional<Long> owner = mapper.findProductSellerId(product.productId());
        if (owner.isPresent() && owner.get() != sellerId) {
            throw new DemoDataException("데모 기본 상품 ID " + product.productId() + "를 다른 판매자가 쓰고 있습니다");
        }
        if (owner.isEmpty()) {
            mapper.insertProduct(product.productId(), sellerId, product.categoryId(), product.name(), product.price(),
                    product.shippingFee(), now);
        } else {
            mapper.restoreProduct(product.productId(), sellerId, product.categoryId(), product.name(), product.price(),
                    product.shippingFee(), now);
        }

        Optional<Long> imageOwner = mapper.findImageSellerId(product.imageKey());
        if (imageOwner.isPresent() && imageOwner.get() != sellerId) {
            throw new DemoDataException("데모 기본 이미지를 다른 판매자가 쓰고 있습니다 (상품 " + product.productId() + ")");
        }
        if (imageOwner.isEmpty()) {
            mapper.insertImage(sellerId, product.imageKey(), imageSize, now);
        }
        mapper.detachOtherImages(product.productId(), product.imageKey());
        mapper.linkImage(product.imageKey(), product.productId(), sellerId);
    }

    private List<DemoBaseProduct> baseProducts() {
        return DemoCatalog.baseProducts(demoProperties.protectedProductIds());
    }
}