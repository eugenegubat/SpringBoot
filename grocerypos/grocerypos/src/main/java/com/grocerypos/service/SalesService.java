package com.grocerypos.service;

import com.grocerypos.repository.SaleItemRepository;
import com.grocerypos.repository.SaleRepository;
import com.grocerypos.model.Sale;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class SalesService {

    private final SaleRepository saleRepository;
    private final SaleItemRepository saleItemRepository;

    public SalesService(SaleRepository saleRepository, SaleItemRepository saleItemRepository) {
        this.saleRepository = saleRepository;
        this.saleItemRepository = saleItemRepository;
    }

    @Transactional(readOnly = true)
    public List<Sale> getSalesNewestFirst() {
        return saleRepository.findAllByOrderByCreatedAtDesc();
    }

    @Transactional
    public void clearHistory() {
        // Delete child rows first because each sale item references its sale.
        saleItemRepository.deleteAllInBatch();
        saleRepository.deleteAllInBatch();
    }
}
