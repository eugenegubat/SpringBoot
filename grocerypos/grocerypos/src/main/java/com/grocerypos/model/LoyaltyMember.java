package com.grocerypos.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Entity
@Table(name = "loyalty_members", uniqueConstraints = {
        @UniqueConstraint(name = "uk_loyalty_member_card_number", columnNames = "card_number")
})
public class LoyaltyMember {

    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("MMM dd, yyyy, hh:mm a", Locale.ENGLISH);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "card_number", nullable = false, length = 30)
    private String cardNumber;

    @Column(name = "full_name", nullable = false, length = 255)
    private String fullName;

    @Column(name = "total_points", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalPoints = new BigDecimal("0.00");

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    public LoyaltyMember() {
    }

    public LoyaltyMember(String cardNumber, String fullName) {
        this.cardNumber = cardNumber;
        this.fullName = fullName;
    }

    @PrePersist
    void setCreatedAtIfMissing() {
        if (createdAt == null) {
            createdAt = LocalDateTime.now();
        }
        if (totalPoints == null) {
            totalPoints = new BigDecimal("0.00");
        }
    }

    public Long getId() { return id; }
    public String getCardNumber() { return cardNumber; }
    public void setCardNumber(String cardNumber) { this.cardNumber = cardNumber; }
    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }
    public BigDecimal getTotalPoints() { return totalPoints; }
    public void setTotalPoints(BigDecimal totalPoints) { this.totalPoints = totalPoints; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public String getFormattedCreatedAt() {
        return createdAt == null ? "Not available" : createdAt.format(DISPLAY_DATE);
    }
}
