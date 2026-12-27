package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.common.exception.DuplicateResourceException;
import com.bajaj.inventory_backend.sales.PaymentMethod;
import com.bajaj.inventory_backend.sales.Sale;
import com.bajaj.inventory_backend.sales.SaleStatus;
import com.bajaj.inventory_backend.sales.SalesRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.math.RoundingMode;

@Service
public class SalesReturnSettlementService {

    private final SalesReturnRepository returnRepository;
    private final SalesReturnSettlementRepository settlementRepository;
    private final SalesRepository salesRepository;
    private final ExchangeOriginalCreditCalculator originalCreditCalculator;
    private final ReturnService returnService;

    public SalesReturnSettlementService(
            SalesReturnRepository returnRepository,
            SalesReturnSettlementRepository settlementRepository,
            SalesRepository salesRepository,
            ExchangeOriginalCreditCalculator originalCreditCalculator,
            ReturnService returnService
    ) {
        this.returnRepository = returnRepository;
        this.settlementRepository = settlementRepository;
        this.salesRepository = salesRepository;
        this.originalCreditCalculator = originalCreditCalculator;
        this.returnService = returnService;
    }

    @Transactional(rollbackFor = Exception.class)
    public SalesReturnResponse createSettlement(
            Long returnId,
            SalesReturnSettlementRequest request
    ) {
        if (returnId == null || returnId <= 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A valid sales return ID is required"
            );
        }
        if (request == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Settlement details are required"
            );
        }

        SalesReturn salesReturn = returnRepository.findByIdForUpdate(returnId)
                .orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Sales return not found"
                ));

        if (salesReturn.getStatus() != SalesReturn.ReturnStatus.ACCEPTED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Only an accepted sales return can have a settlement"
            );
        }
        if (salesReturn.getReturnType() != SalesReturn.ReturnType.EXCHANGE) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "A settlement can belong only to an exchange return"
            );
        }
        if (salesReturn.getExchangeSale() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Exchange return does not have a replacement sale"
            );
        }

        if (settlementRepository.existsBySalesReturn_Id(returnId)) {
            throw new DuplicateResourceException(
                    "A settlement already exists for this sales return"
            );
        }

        Sale replacementSale =
                salesRepository.findByIdForUpdate(
                        salesReturn.getExchangeSale().getId()
                ).orElseThrow(() -> new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Replacement sale not found"
                ));

        if (!replacementSale.getId().equals(salesReturn.getExchangeSale().getId())) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Settlement replacement sale does not match the exchange return"
            );
        }
        if (replacementSale.getStatus() != SaleStatus.COMPLETED) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "The replacement sale must be completed"
            );
        }
        if (settlementRepository.existsByReplacementSale_Id(
                replacementSale.getId()
        )) {
            throw new DuplicateResourceException(
                    "The replacement sale is already linked to another settlement"
            );
        }

        BigDecimal replacementSaleTotal =
                validateScaleAndNonNegative(
                        replacementSale.getTotal(),
                        "Replacement sale total"
                );
        BigDecimal originalSaleCredit =
                validateScaleAndNonNegative(
                        originalCreditCalculator.calculate(salesReturn),
                        "Original sale credit"
                );

        ExchangeAccountingCalculator.Settlement accounting =
                ExchangeAccountingCalculator.calculate(
                        originalSaleCredit,
                        replacementSaleTotal
                );

        PaymentMethod customerPaymentMethod =
                request.customerPaymentMethod();
        String customerPaymentReference =
                normalizeReference(request.customerPaymentReference());
        BigDecimal amountTendered = null;
        BigDecimal changeDue = null;

        if (accounting.customerAmountPaid().signum() == 0) {
            if (customerPaymentMethod != null
                    || customerPaymentReference != null
                    || request.amountTendered() != null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "A zero customer payment cannot contain payment details"
                );
            }
        } else {
            if (customerPaymentMethod == null) {
                throw new ResponseStatusException(
                        HttpStatus.BAD_REQUEST,
                        "Customer payment method is required"
                );
            }

            if (customerPaymentMethod == PaymentMethod.CASH) {
                if (customerPaymentReference != null) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Payment reference is not allowed for CASH exchange payments"
                    );
                }
                amountTendered = validateScaleAndNonNegative(
                        request.amountTendered(),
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
            } else {
                if (request.amountTendered() != null) {
                    throw new ResponseStatusException(
                            HttpStatus.BAD_REQUEST,
                            "Non-cash payment cannot contain amount tendered"
                    );
                }
            }
        }

        if (accounting.customerRefundAmount().signum() > 0
                && request.customerRefundMethod() == null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Customer refund method is required"
            );
        }
        if (accounting.customerRefundAmount().signum() == 0
                && request.customerRefundMethod() != null) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Customer refund method is not allowed"
            );
        }

        if (accounting.customerAmountPaid().signum() > 0
                && customerPaymentReference != null
                && customerPaymentReference.length() > 100) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Customer payment reference cannot exceed 100 characters"
            );
        }

        SalesReturnSettlement settlement =
                new SalesReturnSettlement();
        settlement.setSalesReturn(salesReturn);
        settlement.setReplacementSale(replacementSale);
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
                        : customerPaymentMethod
        );
        settlement.setCustomerPaymentReference(
                accounting.customerAmountPaid().signum() == 0
                        ? null
                        : customerPaymentReference
        );
        settlement.setAmountTendered(amountTendered);
        settlement.setChangeDue(changeDue);
        settlement.setCustomerRefundAmount(
                accounting.customerRefundAmount());
        settlement.setCustomerRefundMethod(
                accounting.customerRefundAmount().signum() == 0
                        ? null
                        : request.customerRefundMethod()
        );

        try {
            settlement.validate();
            SalesReturnSettlement savedSettlement =
                    settlementRepository.saveAndFlush(settlement);
            salesReturn.setSettlement(savedSettlement);
            return returnService.mapToResponse(salesReturn);
        } catch (DataIntegrityViolationException ex) {
            if (isSettlementUniqueViolation(ex)) {
                throw new DuplicateResourceException(
                        "A settlement already exists for this return");
            }
            throw ex;
        }
    }

    private boolean isSettlementUniqueViolation(
            DataIntegrityViolationException ex
    ) {
        Throwable current = ex;
        while (current != null) {
            if (current instanceof ConstraintViolationException violation) {
                if ("23505".equals(violation.getSQLState())
                        && "uq_sales_return_settlements_sales_return"
                                .equals(violation.getConstraintName())) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private BigDecimal validateScaleAndNonNegative(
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

    private String normalizeReference(String reference) {
        if (reference == null) {
            return null;
        }
        String trimmed = reference.trim();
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
}
