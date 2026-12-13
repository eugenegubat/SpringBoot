package com.grocerypos.controller;

import com.grocerypos.model.Sale;
import com.grocerypos.security.SessionAuthorization;
import com.grocerypos.service.SalesService;
import jakarta.servlet.http.HttpSession;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.TemporalAdjusters;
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
        LocalDate today = LocalDate.now();
        LocalDate weekStart = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        YearMonth currentMonth = YearMonth.from(today);
        PeriodTotals todayTotals = new PeriodTotals();
        PeriodTotals weekTotals = new PeriodTotals();
        PeriodTotals monthTotals = new PeriodTotals();
        PeriodTotals allTimeTotals = new PeriodTotals();

        for (Sale sale : sales) {
            allTimeTotals.add(sale);
            if (sale.getCreatedAt() == null) {
                continue;
            }

            LocalDate saleDate = sale.getCreatedAt().toLocalDate();
            if (saleDate.equals(today)) {
                todayTotals.add(sale);
            }
            if (!saleDate.isBefore(weekStart) && !saleDate.isAfter(today)) {
                weekTotals.add(sale);
            }
            if (YearMonth.from(saleDate).equals(currentMonth)) {
                monthTotals.add(sale);
            }
        }

        model.addAttribute("sales", sales);
        model.addAttribute("transactionCount", allTimeTotals.transactions);
        model.addAttribute("totalSales", allTimeTotals.totalSales);
        model.addAttribute("todaySales", todayTotals.totalSales);
        model.addAttribute("todayTransactions", todayTotals.transactions);
        model.addAttribute("weekSales", weekTotals.totalSales);
        model.addAttribute("weekTransactions", weekTotals.transactions);
        model.addAttribute("monthSales", monthTotals.totalSales);
        model.addAttribute("monthTransactions", monthTotals.transactions);
        model.addAttribute("allTimeSales", allTimeTotals.totalSales);
        model.addAttribute("allTimeTransactions", allTimeTotals.transactions);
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

    private static final class PeriodTotals {
        private BigDecimal totalSales = BigDecimal.ZERO;
        private int transactions;

        private void add(Sale sale) {
            totalSales = totalSales.add(sale.getTotalAmount());
            transactions++;
        }
    }
}
