package com.grocerypos.controller;

import com.grocerypos.model.Sale;
import com.grocerypos.security.SessionAuthorization;
import com.grocerypos.service.SalesService;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/sales")
public class SalesController {

    private final SalesService salesService;
    private final SessionAuthorization authorization;

    public SalesController(SalesService salesService, SessionAuthorization authorization) {
        this.salesService = salesService;
        this.authorization = authorization;
    }

    @GetMapping
    public String listSales(Model model, HttpSession session) {
        authorization.requireAuthenticated(session);
        List<Sale> sales = salesService.getSalesNewestFirst();
        BigDecimal totalSales = BigDecimal.ZERO;
        for (Sale sale : sales) {
            totalSales = totalSales.add(sale.getTotalAmount());
        }

        model.addAttribute("sales", sales);
        model.addAttribute("transactionCount", sales.size());
        model.addAttribute("totalSales", totalSales);
        model.addAttribute("isAdmin", authorization.isAdmin(session));
        return "sales";
    }

    @PostMapping("/clear")
    public String clearHistory(HttpSession session, RedirectAttributes redirectAttributes) {
        authorization.requireAdmin(session);
        salesService.clearHistory();
        redirectAttributes.addFlashAttribute("successMessage", "Sales history cleared successfully.");
        return "redirect:/sales";
    }
}
