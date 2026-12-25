package com.bajaj.inventory_backend.returns;

import com.bajaj.inventory_backend.common.exception.DuplicateResourceException;
import com.bajaj.inventory_backend.common.exception.GlobalExceptionHandler;
import com.bajaj.inventory_backend.common.exception.InsufficientStockException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ExtendWith(MockitoExtension.class)
class SalesReturnSettlementControllerTest {

    private MockMvc mockMvc;
    private ObjectMapper objectMapper;

    @Mock
    private SalesReturnSettlementService settlementService;

    @Mock
    private ReturnService returnService;

    @BeforeEach
    void setUp() {
        objectMapper = new ObjectMapper();
        objectMapper.findAndRegisterModules();

        ReturnController returnController =
                new ReturnController(returnService, settlementService);

        mockMvc = MockMvcBuilders.standaloneSetup(returnController)
                .setControllerAdvice(new GlobalExceptionHandler())
                .build();
    }

    @Test
    void duplicateSettlementReturnsConflict() throws Exception {
        when(settlementService.createSettlement(
                eq(1L),
                any(SalesReturnSettlementRequest.class)
        )).thenThrow(new DuplicateResourceException(
                "A settlement already exists for this sales return"));

        SalesReturnSettlementRequest request =
                new SalesReturnSettlementRequest(
                        null,
                        null,
                        null,
                        null
                );

        mockMvc.perform(post("/api/v1/returns/1/settlement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }

    @Test
    void unrelatedDatabaseIntegrityViolationReturnsInternalServerError()
            throws Exception {
        when(settlementService.createSettlement(
                eq(1L),
                any(SalesReturnSettlementRequest.class)
        )).thenThrow(new DataIntegrityViolationException(
                "Unrelated database integrity violation"));

        SalesReturnSettlementRequest request =
                new SalesReturnSettlementRequest(
                        null,
                        null,
                        null,
                        null
                );

        mockMvc.perform(post("/api/v1/returns/1/settlement")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isInternalServerError());
    }

    @Test
    void insufficientReplacementStockReturnsConflict() throws Exception {
        when(returnService.createReturn(
                any(SalesReturnRequest.class),
                org.mockito.ArgumentMatchers.isNull()
        )).thenThrow(new InsufficientStockException(
                101L,
                "Replacement product",
                2,
                1
        ));

        SalesReturnRequest request = new SalesReturnRequest(
                1L,
                SalesReturn.ReturnType.EXCHANGE,
                "Replacement exchange",
                null,
                null,
                java.util.List.of(
                        new SalesReturnRequest.ReturnItemRequest(11L, 1)
                ),
                new ExchangeReplacementRequest(
                        java.util.List.of(
                                new ExchangeReplacementItemRequest(101L, 2)
                        ),
                        null,
                        null,
                        null,
                        null
                )
        );

        mockMvc.perform(post("/api/v1/returns")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isConflict());
    }
}
