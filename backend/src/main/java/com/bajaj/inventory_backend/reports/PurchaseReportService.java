package com.bajaj.inventory_backend.reports;

import com.bajaj.inventory_backend.purchase.PurchaseStatus;
import com.bajaj.inventory_backend.repository.PurchaseRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

@Service
@Transactional(readOnly = true)
public class PurchaseReportService {

    private final PurchaseRepository purchaseRepository;

    public PurchaseReportService(
            PurchaseRepository purchaseRepository) {
        this.purchaseRepository = purchaseRepository;
    }

    public PurchaseReportResponse getPurchaseReport(
            LocalDate fromDate,
            LocalDate toDate) {

        if (fromDate == null || toDate == null) {
            throw new IllegalArgumentException(
                    "Both fromDate and toDate are required");
        }

        if (fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException(
                    "fromDate cannot be after toDate");
        }

        var totals = purchaseRepository.getPurchaseTotals(
                PurchaseStatus.RECEIVED,
                fromDate,
                toDate
        );

        return new PurchaseReportResponse(
                fromDate,
                toDate,
                totals.getTotalPurchases(),
                totals.getTotalDiscounts(),
                totals.getTotalTransactions()
        );
    }
}