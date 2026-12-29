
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

    // Report for all suppliers
    public PurchaseReportResponse getPurchaseReport(
            LocalDate fromDate,
            LocalDate toDate) {

        return getPurchaseReport(fromDate, toDate, null);
    }

    // Report for a selected supplier
    public PurchaseReportResponse getPurchaseReport(
            LocalDate fromDate,
            LocalDate toDate,
            Long supplierId) {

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
                toDate,
                supplierId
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
