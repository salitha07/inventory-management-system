package com.bajaj.inventory_backend.inventory.config;

import com.bajaj.inventory_backend.inventory.core.InventoryOperations;
import com.bajaj.inventory_backend.inventory.core.InventoryPorts.AtomicStockStore;
import com.bajaj.inventory_backend.inventory.core.InventoryPorts.OperationPolicy;
import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class InventoryOperationsConfig {

    @Bean
    public Clock inventoryClock() {
        return Clock.systemUTC();
    }

    @Bean
    public InventoryOperations inventoryOperations(
            AtomicStockStore store,
            OperationPolicy policy,
            Clock inventoryClock) {
        return new InventoryOperations(store, policy, inventoryClock);
    }
}
