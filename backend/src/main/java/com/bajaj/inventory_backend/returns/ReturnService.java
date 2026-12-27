package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.entity.User;
import com.bajaj.inventory_backend.common.exception.IdempotencyConflictException;
import com.bajaj.inventory_backend.sales.PaymentMethod;
import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleItem;
import com.bajaj.inventory_backend.sales.SaleStatus;
import com.bajaj.inventory_backend.sales.SalesService;
import com.bajaj.inventory_backend.sales.SalesRepository;
import com.bajaj.inventory_backend.sales.dto.SaleItemRequest;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

@Service
@Transactional(readOnly = true)
public class ReturnService {

    private final SalesReturnRepository returnRepository;
    private final SalesReturnItemRepository returnItemRepository;
    private final SalesRepository salesRepository;
    private final ReturnActorResolver actorResolver;
    private final ReturnInventoryService returnInventoryService;
    private final Clock clock;
    private final SalesService salesService;
    private final SalesReturnSettlementRepository settlementRepository;
    private final ExchangeOriginalCreditCalculator originalCreditCalculator;

    public ReturnService(
            SalesReturnRepository returnRepository,
            SalesReturnItemRepository returnItemRepository,
            SalesRepository salesRepository,
            ReturnActorResolver actorResolver,
            ReturnInventoryService returnInventoryService,
            Clock clock
    ) {
        this.returnRepository = returnRepository;
        this.returnItemRepository = returnItemRepository;
        this.salesRepository = salesRepository;
        this.actorResolver = actorResolver;
        this.returnInventoryService = returnInventoryService;
        this.clock = clock;
        this.salesService = null;
        this.settlementRepository = null;
        this.originalCreditCalculator = null;
    }

    @Autowired
    public ReturnService(
            SalesReturnRepository returnRepository,
            SalesReturnItemRepository returnItemRepository,
            SalesRepository salesRepository,
            ReturnActorResolver actorResolver,
            ReturnInventoryService returnInventoryService,
            SalesService salesService,
            SalesReturnSettlementRepository settlementRepository,
            ExchangeOriginalCreditCalculator originalCreditCalculator,
            Clock clock
    ) {
        this.returnRepository = returnRepository;
        this.returnItemRepository = returnItemRepository;
        this.salesRepository = salesRepository;
        this.actorResolver = actorResolver;
        this.returnInventoryService = returnInventoryService;
        this.salesService = salesService;
        this.settlementRepository = settlementRepository;
        this.originalCreditCalculator = originalCreditCalculator;
        this.clock = clock;
    }

    @Transactional(readOnly = false, rollbackFor = Exception.class)
    public SalesReturnResponse createReturn(SalesReturnRequest request) {
        return createReturnRequest(request, null);
    }

    @Transactional(readOnly = false, rollbackFor = Exception.class)
    public SalesReturnResponse createReturn(
            SalesReturnRequest request,
            String idempotencyKey
    ) {
        return createReturnRequest(request, idempotencyKey);
    }

    private SalesReturnResponse createReturnRequest(
            SalesReturnRequest request,
            String idempotencyKey
    ) {
        if (request == null
                || request.returnType() != SalesReturn.ReturnType.EXCHANGE
                || request.exchange() == null) {
            return createReturnInTransactionBody(
                    request,
                    idempotencyKey,
                    null
            );
        }

        String normalizedKey = normalizeIdempotencyKey(idempotencyKey);
        String requestHash = calculateCanonicalRequestHash(
                normalizedKey,
                request
        );

        java.util.Optional<SalesReturn> existing =
                returnRepository.findByIdempotencyKey(normalizedKey);
        if (existing.isPresent()) {
            if (normalizedHashEquals(
                    existing.get().getRequestHash(),
                    requestHash
            )) {
                return mapToResponse(existing.get());
            }
            throw new IdempotencyConflictException(
                    normalizedKey,
                    requestHash,
                    "The idempotency key has already been used with a different request"
            );
        }

        return createReturnInTransactionBody(
                request,
                normalizedKey,
                requestHash
        );
    }

    @Transactional(
            propagation = org.springframework.transaction.annotation.Propagation.REQUIRED,
            rollbackFor = Exception.class
    )
    public SalesReturnResponse createReturnInTransaction(
            SalesReturnRequest request,
            String idempotencyKey,
            String requestHash
    ) {
        return createReturnInTransactionBody(
                request,
                idempotencyKey,
                requestHash
        );
    }

    private SalesReturnResponse createReturnInTransactionBody(
            SalesReturnRequest request,
            String idempotencyKey,
            String requestHash
    ) {
        if (request == null || request.items() == null || request.items().isEmpty()) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "At least one return item is required"
            );
        }

        String normalizedIdempotencyKey =
                normalizeIdempotencyKey(idempotencyKey);

        Sale sale = salesRepository.findByIdForUpdate(request.saleId())
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Original sale not found"
                ));

        if (sale.getStatus() != SaleStatus.COMPLETED
                && sale.getStatus() != SaleStatus.PARTIALLY_REFUNDED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only completed or partially refunded sales can be returned"
            );
        }

        Instant now = clock.instant();

        if (sale.getSaleDate() == null
                || sale.getSaleDate().isAfter(now)
                || now.isAfter(sale.getSaleDate().plus(7, ChronoUnit.DAYS))) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Returns are allowed only within 7 days of the sale"
            );
        }

        SalesReturn.ReturnType returnType = request.returnType();

        if (returnType == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST, "Return type is required"
            );
        }

        Sale exchangeSale = null;
        PaymentMethod refundMethod = request.refundMethod();

        if (returnType == SalesReturn.ReturnType.REFUND) {
            if (refundMethod == null
                    || request.exchangeSaleId() != null
                    || request.exchange() != null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A refund requires a refund method and cannot include an exchange sale"
                );
            }
        } else {
            if (request.exchange() == null
                    && (request.exchangeSaleId() == null || refundMethod != null)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "An exchange requires a replacement sale ID and cannot include a refund method"
                );
            }

            if (request.exchange() != null && refundMethod != null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A combined exchange cannot include a refund method"
                );
            }

            if (request.exchange() == null) {
                exchangeSale = salesRepository.findById(request.exchangeSaleId())
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.NOT_FOUND, "Replacement sale not found"
                    ));
                if (exchangeSale.getId().equals(sale.getId())
                        || exchangeSale.getStatus() != SaleStatus.COMPLETED) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "The replacement must be a different completed sale"
                    );
                }
            }
        }

        Set<Long> requestedSaleItemIds = new HashSet<>();
        BigDecimal totalRefund = BigDecimal.ZERO;

        SalesReturn salesReturn = new SalesReturn();
        salesReturn.setReturnNumber(
                "RET-" + UUID.randomUUID().toString().replace("-", "").substring(0, 24)
        );
        salesReturn.setSale(sale);
        salesReturn.setReturnType(returnType);
        salesReturn.setStatus(SalesReturn.ReturnStatus.ACCEPTED);
        salesReturn.setReason(
                request.reason() == null || request.reason().isBlank()
                        ? null
                        : request.reason().trim()
        );
        salesReturn.setRefundMethod(refundMethod);
        salesReturn.setExchangeSale(exchangeSale);
        if (normalizedIdempotencyKey != null
                && requestHash != null) {
            salesReturn.setIdempotencyKey(normalizedIdempotencyKey);
            salesReturn.setRequestHash(requestHash);
        }

        User processor = actorResolver.requireReturnUser();
        salesReturn.setProcessedBy(processor);

        for (SalesReturnRequest.ReturnItemRequest requestedItem : request.items()) {
            if (requestedItem == null
                    || requestedItem.saleItemId() == null
                    || requestedItem.quantity() == null
                    || requestedItem.quantity() <= 0) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST, "Each return item needs a valid sale item and quantity"
                );
            }

            Long saleItemId = requestedItem.saleItemId();

            if (!requestedSaleItemIds.add(saleItemId)) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A sale item cannot appear more than once in the same return"
                );
            }

            SaleItem saleItem = sale.getItems().stream()
                    .filter(item -> saleItemId.equals(item.getId()))
                    .findFirst()
                    .orElseThrow(() -> new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "The requested item does not belong to the original sale"
                    ));

            Long previouslyReturned = returnItemRepository
                    .sumQuantityBySaleItemIdAndStatus(
                            saleItemId, SalesReturn.ReturnStatus.ACCEPTED
                    );

            long alreadyReturned = previouslyReturned == null ? 0 : previouslyReturned;
            long totalRequested = alreadyReturned + requestedItem.quantity();

            if (totalRequested > saleItem.getQuantity()) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Return quantity exceeds the remaining quantity for sale item " + saleItemId
                );
            }

            BigDecimal unitRefundAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            BigDecimal lineAmount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);

            if (returnType == SalesReturn.ReturnType.REFUND) {
                Long previouslyRefundedQuantity = returnItemRepository
                        .sumQuantityBySaleItemIdAndStatusAndReturnType(
                                saleItemId,
                                SalesReturn.ReturnStatus.ACCEPTED,
                                SalesReturn.ReturnType.REFUND
                        );

                long cumulativeRefundedQuantity =
                        (previouslyRefundedQuantity == null ? 0 : previouslyRefundedQuantity)
                                + requestedItem.quantity();

                BigDecimal discountedLineTotal =
                        calculateDiscountedLineTotals(sale).get(saleItemId);

                BigDecimal cumulativeRefundTarget = discountedLineTotal
                        .multiply(BigDecimal.valueOf(cumulativeRefundedQuantity))
                        .divide(
                                BigDecimal.valueOf(saleItem.getQuantity()),
                                2,
                                RoundingMode.HALF_UP
                        );

                BigDecimal previouslyRefundedAmount = returnItemRepository
                        .sumRefundAmountBySaleItemIdAndStatusAndReturnType(
                                saleItemId,
                                SalesReturn.ReturnStatus.ACCEPTED,
                                SalesReturn.ReturnType.REFUND
                        );

                if (previouslyRefundedAmount == null) {
                    previouslyRefundedAmount = BigDecimal.ZERO;
                }

                lineAmount = cumulativeRefundTarget
                        .subtract(previouslyRefundedAmount)
                        .setScale(2, RoundingMode.HALF_UP);

                if (lineAmount.signum() < 0) {
                    throw new IllegalStateException(
                            "Calculated refund amount cannot be negative"
                    );
                }

                unitRefundAmount = lineAmount.divide(
                        BigDecimal.valueOf(requestedItem.quantity()),
                        2,
                        RoundingMode.HALF_UP
                );
            }

            SalesReturnItem returnItem = new SalesReturnItem();
            returnItem.setSaleItem(saleItem);
            returnItem.setProductId(saleItem.getProductId());
            returnItem.setQuantity(requestedItem.quantity());
            returnItem.setUnitRefundAmount(unitRefundAmount);
            returnItem.setLineRefundAmount(lineAmount);

            salesReturn.addItem(returnItem);
            totalRefund = totalRefund.add(lineAmount);
        }

        BigDecimal originalSaleCreditForExchange = null;
        if (request.exchange() != null) {
            if (this.salesService == null
                    || this.settlementRepository == null
                    || this.originalCreditCalculator == null) {
                throw new IllegalStateException(
                        "Combined exchange services are not configured");
            }

            originalSaleCreditForExchange =
                    originalCreditCalculator.calculate(salesReturn);

            List<SaleItemRequest> replacementItems =
                    request.exchange().replacementItems().stream()
                            .map(item -> new SaleItemRequest(
                                    item.productId(),
                                    item.quantity()
                            ))
                            .toList();

            exchangeSale = salesService.createExchangeReplacementSale(
                    sale.getCustomerId(),
                    replacementItems,
                    originalSaleCreditForExchange,
                    request.exchange().customerPaymentMethod(),
                    request.exchange().amountTendered(),
                    request.exchange().customerPaymentReference(),
                    processor
            );
            salesReturn.setExchangeSale(exchangeSale);
        }

        salesReturn.setRefundAmount(
                returnType == SalesReturn.ReturnType.REFUND
                        ? totalRefund.setScale(2, RoundingMode.HALF_UP)
                        : BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP)
        );

        SalesReturn savedReturn;
        savedReturn = returnRepository.saveAndFlush(salesReturn);

        if (request.exchange() != null) {
                ExchangeAccountingCalculator.Settlement accounting =
                        ExchangeAccountingCalculator.calculate(
                                originalSaleCreditForExchange,
                                validateSettlementMoney(
                                        exchangeSale.getTotal(),
                                        "Replacement sale total"
                                )
                        );

                String paymentReference =
                        normalizePaymentReference(
                                request.exchange().customerPaymentReference()
                        );
                BigDecimal amountTendered = null;
                BigDecimal changeDue = null;

                if (accounting.customerAmountPaid().signum() > 0
                        && request.exchange().customerPaymentMethod()
                        == PaymentMethod.CASH) {
                    amountTendered = validateSettlementMoney(
                            request.exchange().amountTendered(),
                            "Amount tendered"
                    );
                    if (amountTendered.compareTo(
                            accounting.customerAmountPaid()) < 0) {
                        throw new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "Amount tendered must cover customer amount paid"
                        );
                    }
                    changeDue = amountTendered
                            .subtract(accounting.customerAmountPaid())
                            .setScale(2, RoundingMode.HALF_UP);
                }

                SalesReturnSettlement settlement =
                        new SalesReturnSettlement();
                settlement.setSalesReturn(savedReturn);
                settlement.setReplacementSale(exchangeSale);
                settlement.setOriginalSaleCredit(
                        accounting.originalSaleCredit());
                settlement.setReplacementSaleTotal(
                        accounting.replacementSaleTotal());
                settlement.setExchangeCreditApplied(
                        accounting.exchangeCreditApplied());
                settlement.setCustomerAmountPaid(
                        accounting.customerAmountPaid());
                settlement.setCustomerPaymentMethod(
                        accounting.customerAmountPaid().signum() == 0
                                ? null
                                : request.exchange().customerPaymentMethod()
                );
                settlement.setCustomerPaymentReference(
                        accounting.customerAmountPaid().signum() == 0
                                ? null
                                : paymentReference
                );
                settlement.setAmountTendered(amountTendered);
                settlement.setChangeDue(changeDue);
                settlement.setCustomerRefundAmount(
                        accounting.customerRefundAmount());
                settlement.setCustomerRefundMethod(
                        accounting.customerRefundAmount().signum() == 0
                                ? null
                                : request.exchange().customerRefundMethod()
                );

                settlement.validate();
                SalesReturnSettlement savedSettlement =
                        settlementRepository.saveAndFlush(settlement);
                savedReturn.setSettlement(savedSettlement);
        }

        // Stock restoration and return persistence share this transaction.
        returnInventoryService.restoreReturnedStock(savedReturn);

        if (savedReturn.getReturnType() == SalesReturn.ReturnType.REFUND) {
            boolean fullyRefunded = sale.getItems().stream().allMatch(saleItem -> {
                Long returnedQuantity =
                        returnItemRepository.sumQuantityBySaleItemIdAndStatusAndReturnType(
                                saleItem.getId(),
                                SalesReturn.ReturnStatus.ACCEPTED,
                                SalesReturn.ReturnType.REFUND);
                return returnedQuantity != null
                        && returnedQuantity >= saleItem.getQuantity();
            });

            sale.setStatus(fullyRefunded
                    ? SaleStatus.REFUNDED
                    : SaleStatus.PARTIALLY_REFUNDED);
        }

        return mapToResponse(savedReturn);
    }

    private boolean normalizedHashEquals(String existing, String requested) {
        return existing != null
                && requested != null
                && existing.equalsIgnoreCase(requested);
    }

    private String normalizeIdempotencyKey(String idempotencyKey) {
        if (idempotencyKey == null) {
            return null;
        }
        String trimmed = idempotencyKey.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 64) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Idempotency-Key cannot exceed 64 characters"
            );
        }
        return trimmed;
    }

    String calculateCanonicalRequestHash(
            String idempotencyKey,
            SalesReturnRequest request
    ) {
        StringBuilder canonical = new StringBuilder();
        appendCanonical(canonical, "saleId", request.saleId());
        appendCanonical(canonical, "returnType",
                request.returnType() == null
                        ? null
                        : request.returnType().name());
        appendCanonical(canonical, "reason",
                normalizeCanonicalText(request.reason()));
        appendCanonical(canonical, "refundMethod",
                request.refundMethod() == null
                        ? null
                        : request.refundMethod().name());
        appendCanonical(canonical, "exchangeSaleId",
                request.exchangeSaleId());

        if (request.items() != null) {
            List<SalesReturnRequest.ReturnItemRequest> items =
                    new java.util.ArrayList<>(request.items());
            items.sort((left, right) ->
                    left.saleItemId().compareTo(right.saleItemId()));
            canonical.append("|items=[");
            for (int i = 0; i < items.size(); i++) {
                SalesReturnRequest.ReturnItemRequest item = items.get(i);
                canonical.append(item.saleItemId())
                        .append(":")
                        .append(item.quantity());
                if (i + 1 < items.size()) {
                    canonical.append(",");
                }
            }
            canonical.append("]");
        }

        if (request.exchange() != null) {
            canonical.append("|exchange=[");
            List<ExchangeReplacementItemRequest> replacementItems =
                    new java.util.ArrayList<>(
                            request.exchange().replacementItems()
                    );
            replacementItems.sort((left, right) ->
                    left.productId().compareTo(right.productId()));
            for (int i = 0; i < replacementItems.size(); i++) {
                ExchangeReplacementItemRequest item =
                        replacementItems.get(i);
                canonical.append(item.productId())
                        .append(":")
                        .append(item.quantity());
                if (i + 1 < replacementItems.size()) {
                    canonical.append(",");
                }
            }
            canonical.append("]");
            appendCanonical(
                    canonical,
                    "customerPaymentMethod",
                    request.exchange().customerPaymentMethod() == null
                            ? null
                            : request.exchange().customerPaymentMethod().name()
            );
            appendCanonical(
                    canonical,
                    "customerPaymentReference",
                    normalizeCanonicalText(
                            request.exchange().customerPaymentReference()
                    )
            );
            appendCanonical(
                    canonical,
                    "amountTendered",
                    canonicalMoney(request.exchange().amountTendered())
            );
            appendCanonical(
                    canonical,
                    "customerRefundMethod",
                    request.exchange().customerRefundMethod() == null
                            ? null
                            : request.exchange().customerRefundMethod().name()
            );
        }

        try {
            MessageDigest digest =
                    MessageDigest.getInstance("SHA-256");
            byte[] bytes = digest.digest(
                    canonical.toString().getBytes(StandardCharsets.UTF_8)
            );
            StringBuilder result = new StringBuilder(bytes.length * 2);
            for (byte value : bytes) {
                result.append(String.format("%02x", value));
            }
            return result.toString();
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException(
                    "SHA-256 is unavailable",
                    ex
            );
        }
    }

    private void appendCanonical(
            StringBuilder canonical,
            String name,
            Object value
    ) {
        canonical.append("|")
                .append(name)
                .append("=")
                .append(value == null ? "<null>" : value);
    }

    private String normalizeCanonicalText(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private String canonicalMoney(BigDecimal value) {
        if (value == null) {
            return null;
        }
        if (value.scale() > 2) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Monetary value must have no more than two decimal places"
            );
        }
        if (value.signum() < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Monetary value cannot be negative"
            );
        }
        return value.setScale(2, RoundingMode.UNNECESSARY).toPlainString();
    }

    private String normalizePaymentReference(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        if (trimmed.isEmpty()) {
            return null;
        }
        if (trimmed.length() > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Customer payment reference cannot exceed 100 characters"
            );
        }
        return trimmed;
    }

    private BigDecimal validateSettlementMoney(
            BigDecimal value,
            String name
    ) {
        if (value == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    name + " is required"
            );
        }
        if (value.scale() > 2) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    name + " must have no more than two decimal places"
            );
        }
        if (value.signum() < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    name + " cannot be negative"
            );
        }
        return value.setScale(2, RoundingMode.HALF_UP);
    }


    private Map<Long, BigDecimal> calculateDiscountedLineTotals(Sale sale) {
        List<SaleItem> saleItems = sale.getItems();

        BigInteger subtotalCents = sale.getSubtotal()
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .toBigIntegerExact();

        BigInteger discountCents = sale.getDiscount()
                .setScale(2, RoundingMode.HALF_UP)
                .movePointRight(2)
                .toBigIntegerExact();

        if (discountCents.signum() < 0 || discountCents.compareTo(subtotalCents) > 0) {
            throw new IllegalStateException("Sale discount is outside the valid range");
        }

        Map<Long, BigInteger> discountAllocations = new HashMap<>();
        Map<Long, BigInteger> remainders = new HashMap<>();
        Map<Long, BigInteger> grossAmounts = new HashMap<>();
        BigInteger allocatedCents = BigInteger.ZERO;

        for (SaleItem item : saleItems) {
            BigInteger grossCents = item.getLineTotal()
                    .setScale(2, RoundingMode.HALF_UP)
                    .movePointRight(2)
                    .toBigIntegerExact();

            grossAmounts.put(item.getId(), grossCents);

            if (subtotalCents.signum() == 0) {
                discountAllocations.put(item.getId(), BigInteger.ZERO);
                remainders.put(item.getId(), BigInteger.ZERO);
                continue;
            }

            BigInteger[] allocation = discountCents
                    .multiply(grossCents)
                    .divideAndRemainder(subtotalCents);

            discountAllocations.put(item.getId(), allocation[0]);
            remainders.put(item.getId(), allocation[1]);
            allocatedCents = allocatedCents.add(allocation[0]);
        }

        BigInteger remainingCents = discountCents.subtract(allocatedCents);

        List<SaleItem> allocationOrder = new java.util.ArrayList<>(saleItems);
        allocationOrder.sort((left, right) -> {
            int remainderComparison = remainders.get(right.getId())
                    .compareTo(remainders.get(left.getId()));

            return remainderComparison != 0
                    ? remainderComparison
                    : left.getId().compareTo(right.getId());
        });

        int centsToDistribute = remainingCents.intValueExact();

        if (centsToDistribute > allocationOrder.size()) {
            throw new IllegalStateException("Unable to allocate sale discount precisely");
        }

        for (int i = 0; i < centsToDistribute; i++) {
            Long itemId = allocationOrder.get(i).getId();
            discountAllocations.put(
                    itemId,
                    discountAllocations.get(itemId).add(BigInteger.ONE)
            );
        }

        Map<Long, BigDecimal> discountedTotals = new HashMap<>();

        for (SaleItem item : saleItems) {
            BigInteger netCents = grossAmounts.get(item.getId())
                    .subtract(discountAllocations.get(item.getId()));

            discountedTotals.put(item.getId(), new BigDecimal(netCents, 2));
        }

        return discountedTotals;
    }
    public Page<SalesReturnResponse> getAllReturns(Pageable pageable) {
        return returnRepository.findAllByOrderByReturnDateDesc(pageable)
                .map(this::mapToResponse);
    }

    public SalesReturnResponse getReturnById(Long id) {
        SalesReturn salesReturn = returnRepository.findById(id)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND, "Sales return not found"
                ));

        return mapToResponse(salesReturn);
    }

    public List<SalesReturnResponse> getReturnsBySaleId(Long saleId) {
        return returnRepository.findBySale_IdOrderByReturnDateDesc(saleId)
                .stream()
                .map(this::mapToResponse)
                .toList();
    }

    SalesReturnResponse mapToResponse(SalesReturn salesReturn) {
        List<SalesReturnResponse.ReturnItemResponse> items =
                salesReturn.getItems().stream()
                        .map(item -> new SalesReturnResponse.ReturnItemResponse(
                                item.getId(),
                                item.getSaleItem().getId(),
                                item.getProductId(),
                                item.getQuantity(),
                                item.getUnitRefundAmount(),
                                item.getLineRefundAmount()
                        ))
                        .toList();

        return new SalesReturnResponse(
                salesReturn.getId(),
                salesReturn.getReturnNumber(),
                salesReturn.getSale().getId(),
                salesReturn.getSale().getSaleNumber(),
                salesReturn.getReturnType().name(),
                salesReturn.getStatus().name(),
                salesReturn.getReason(),
                salesReturn.getRefundAmount(),
                salesReturn.getRefundMethod() == null
                        ? null
                        : salesReturn.getRefundMethod().name(),
                salesReturn.getExchangeSale() == null
                        ? null
                        : salesReturn.getExchangeSale().getId(),
                salesReturn.getExchangeSale() == null
                        ? null
                        : salesReturn.getExchangeSale().getSaleNumber(),
                salesReturn.getProcessedBy().getId(),
                salesReturn.getProcessedBy().getFullName(),
                salesReturn.getReturnDate(),
                items,
                salesReturn.getSettlement() == null
                        ? null
                        : mapSettlement(salesReturn.getSettlement())
        );
    }

    SalesReturnSettlementResponse mapSettlementResponse(SalesReturnSettlement settlement) {
        if (settlement == null) {
            return null;
        }
        return new SalesReturnSettlementResponse(
                settlement.getId(),
                settlement.getOriginalSaleCredit(),
                settlement.getReplacementSaleTotal(),
                settlement.getExchangeCreditApplied(),
                settlement.getCustomerAmountPaid(),
                settlement.getCustomerPaymentMethod() == null
                        ? null
                        : settlement.getCustomerPaymentMethod().name(),
                settlement.getCustomerPaymentReference(),
                settlement.getAmountTendered(),
                settlement.getChangeDue(),
                settlement.getCustomerRefundAmount(),
                settlement.getCustomerRefundMethod() == null
                        ? null
                        : settlement.getCustomerRefundMethod().name()
        );
    }

    private SalesReturnResponse.SettlementResponse mapSettlement(
            SalesReturnSettlement settlement
    ) {
        if (settlement == null) {
            return null;
        }
        return new SalesReturnResponse.SettlementResponse(
                settlement.getId(),
                settlement.getOriginalSaleCredit(),
                settlement.getReplacementSaleTotal(),
                settlement.getExchangeCreditApplied(),
                settlement.getCustomerAmountPaid(),
                settlement.getCustomerPaymentMethod() == null
                        ? null
                        : settlement.getCustomerPaymentMethod().name(),
                settlement.getCustomerPaymentReference(),
                settlement.getAmountTendered(),
                settlement.getChangeDue(),
                settlement.getCustomerRefundAmount(),
                settlement.getCustomerRefundMethod() == null
                        ? null
                        : settlement.getCustomerRefundMethod().name()
        );
    }
}
