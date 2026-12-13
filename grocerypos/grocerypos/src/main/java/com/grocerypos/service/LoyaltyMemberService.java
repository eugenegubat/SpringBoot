package com.grocerypos.service;

import com.grocerypos.model.LoyaltyMember;
import com.grocerypos.repository.LoyaltyMemberRepository;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LoyaltyMemberService {

    private final LoyaltyMemberRepository loyaltyMemberRepository;

    public LoyaltyMemberService(LoyaltyMemberRepository loyaltyMemberRepository) {
        this.loyaltyMemberRepository = loyaltyMemberRepository;
    }

    @Transactional
    public void ensureSampleMembers() {
        if (loyaltyMemberRepository.count() != 0) {
            return;
        }
        loyaltyMemberRepository.saveAll(List.of(
                new LoyaltyMember("GUD-1001", "Juan Dela Cruz"),
                new LoyaltyMember("GUD-1002", "Maria Santos"),
                new LoyaltyMember("GUD-1003", "Pedro Reyes")));
    }

    @Transactional(readOnly = true)
    public List<LoyaltyMember> getAllMembers() {
        return loyaltyMemberRepository.findAllByOrderByIdAsc();
    }

    @Transactional(readOnly = true)
    public Optional<LoyaltyMember> findByCardNumber(String cardNumber) {
        return loyaltyMemberRepository.findByCardNumber(normalizeCardNumber(cardNumber));
    }

    @Transactional
    public LoyaltyMember registerMember(String fullName, String cardNumber) {
        String cleanedName = fullName == null ? "" : fullName.trim();
        if (cleanedName.isEmpty()) {
            throw new IllegalArgumentException("Full name is required.");
        }

        String cleanedCardNumber = cardNumber == null ? "" : cardNumber.trim().toUpperCase(Locale.ROOT);
        if (cleanedCardNumber.isEmpty()) {
            cleanedCardNumber = generateCardNumber();
        } else if (loyaltyMemberRepository.existsByCardNumber(cleanedCardNumber)) {
            throw new IllegalArgumentException("That loyalty card number is already registered.");
        }

        return loyaltyMemberRepository.save(new LoyaltyMember(cleanedCardNumber, cleanedName));
    }

    @Transactional
    public boolean removeMember(Long memberId) {
        if (memberId == null) {
            return false;
        }
        return loyaltyMemberRepository.findById(memberId)
                .map(member -> {
                    loyaltyMemberRepository.delete(member);
                    return true;
                })
                .orElse(false);
    }

    private String generateCardNumber() {
        Set<String> existingCardNumbers = new HashSet<>();
        for (LoyaltyMember member : loyaltyMemberRepository.findAll()) {
            existingCardNumbers.add(member.getCardNumber());
        }

        long sequence = 1001;
        String candidate = formatCardNumber(sequence);
        while (existingCardNumbers.contains(candidate)) {
            candidate = formatCardNumber(++sequence);
        }
        return candidate;
    }

    private String formatCardNumber(long sequence) {
        return String.format(Locale.ROOT, "GUD-%04d", sequence);
    }

    private String normalizeCardNumber(String cardNumber) {
        return cardNumber == null ? "" : cardNumber.trim().toUpperCase(Locale.ROOT);
    }
}
