package com.bajaj.inventory_backend.returns;

import jakarta.validation.Valid;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/returns")
public class ReturnController {

    private final ReturnService returnService;
    private final SalesReturnSettlementService settlementService;
    private final ExchangeReturnOrchestrator exchangeOrchestrator;

    public ReturnController(
            ReturnService returnService,
            SalesReturnSettlementService settlementService
    ) {
        this.returnService = returnService;
        this.settlementService = settlementService;
        this.exchangeOrchestrator = null;
    }

    @Autowired
    public ReturnController(
            ReturnService returnService,
            SalesReturnSettlementService settlementService,
            ExchangeReturnOrchestrator exchangeOrchestrator
    ) {
        this.returnService = returnService;
        this.settlementService = settlementService;
        this.exchangeOrchestrator = exchangeOrchestrator;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public SalesReturnResponse createReturn(
            @RequestHeader(value = "Idempotency-Key", required = false)
            String idempotencyKey,
            @Valid @RequestBody SalesReturnRequest request
    ) {
        if (request != null
                && request.returnType() == SalesReturn.ReturnType.EXCHANGE
                && request.exchange() != null
                && exchangeOrchestrator != null) {
            return exchangeOrchestrator.createExchange(
                    request,
                    idempotencyKey
            );
        }
        return returnService.createReturn(request, idempotencyKey);
    }

    @PostMapping("/{returnId}/settlement")
    @ResponseStatus(HttpStatus.CREATED)
    public SalesReturnResponse createSettlement(
            @PathVariable Long returnId,
            @Valid @RequestBody SalesReturnSettlementRequest request
    ) {
        return settlementService.createSettlement(returnId, request);
    }

    @GetMapping
    public Page<SalesReturnResponse> getAllReturns(
            @PageableDefault(size = 10, sort = "returnDate") Pageable pageable
    ) {
        return returnService.getAllReturns(pageable);
    }

    @GetMapping("/{id}")
    public SalesReturnResponse getReturnById(@PathVariable Long id) {
        return returnService.getReturnById(id);
    }

    @GetMapping("/sale/{saleId}")
    public List<SalesReturnResponse> getReturnsBySaleId(
            @PathVariable Long saleId
    ) {
        return returnService.getReturnsBySaleId(saleId);
    }
}
