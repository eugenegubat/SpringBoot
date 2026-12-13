package com.grocerypos.controller;

import com.grocerypos.dto.LoyaltyMemberResponse;
import com.grocerypos.model.LoyaltyMember;
import com.grocerypos.security.SessionAuthorization;
import com.grocerypos.service.LoyaltyMemberService;
import jakarta.servlet.http.HttpSession;
import java.util.Map;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

@Controller
@RequestMapping("/loyalty-members")
public class LoyaltyMemberController {

    private static final String CARD_NOT_FOUND =
            "Loyalty card not found. Please register the member first in Loyalty Members.";

    private final LoyaltyMemberService loyaltyMemberService;
    private final SessionAuthorization authorization;

    public LoyaltyMemberController(
            LoyaltyMemberService loyaltyMemberService,
            SessionAuthorization authorization) {
        this.loyaltyMemberService = loyaltyMemberService;
        this.authorization = authorization;
    }

    @GetMapping
    public String listMembers(Model model, HttpSession session) {
        authorization.requireAuthenticated(session);
        model.addAttribute("members", loyaltyMemberService.getAllMembers());
        return "members";
    }

    @PostMapping
    public String registerMember(
            @RequestParam("fullName") String fullName,
            @RequestParam(value = "cardNumber", required = false) String cardNumber,
            HttpSession session,
            RedirectAttributes redirectAttributes) {
        authorization.requireAuthenticated(session);
        try {
            LoyaltyMember member = loyaltyMemberService.registerMember(fullName, cardNumber);
            redirectAttributes.addFlashAttribute(
                    "successMessage", "Loyalty member registered with card " + member.getCardNumber() + ".");
        } catch (IllegalArgumentException exception) {
            redirectAttributes.addFlashAttribute("errorMessage", exception.getMessage());
        } catch (DataIntegrityViolationException exception) {
            redirectAttributes.addFlashAttribute(
                    "errorMessage", "That loyalty card number is already registered.");
        }
        return "redirect:/loyalty-members";
    }

    @PostMapping("/{id}/remove")
    public String removeMember(
            @PathVariable("id") Long memberId,
            HttpSession session,
            RedirectAttributes redirectAttributes) {
        authorization.requireAuthenticated(session);
        if (loyaltyMemberService.removeMember(memberId)) {
            redirectAttributes.addFlashAttribute("successMessage", "Loyalty member removed.");
        } else {
            redirectAttributes.addFlashAttribute("errorMessage", "Loyalty member not found.");
        }
        return "redirect:/loyalty-members";
    }

    @GetMapping("/lookup")
    @ResponseBody
    public ResponseEntity<?> lookupMember(
            @RequestParam("cardNumber") String cardNumber,
            HttpSession session) {
        authorization.requireAuthenticated(session);
        return loyaltyMemberService.findByCardNumber(cardNumber)
                .<ResponseEntity<?>>map(member -> ResponseEntity.ok(new LoyaltyMemberResponse(
                        member.getCardNumber(), member.getFullName(), member.getTotalPoints())))
                .orElseGet(() -> ResponseEntity.status(HttpStatus.NOT_FOUND)
                        .body(Map.of("message", CARD_NOT_FOUND)));
    }
}
