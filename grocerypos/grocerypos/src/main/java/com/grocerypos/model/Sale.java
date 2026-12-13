package com.grocerypos.model;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@Entity
@Table(name = "sales")
public class Sale {

    private static final DateTimeFormatter DISPLAY_DATE =
            DateTimeFormatter.ofPattern("MMM dd, yyyy, hh:mm a", Locale.ENGLISH);

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "sale_id")
    private Long id;

    @Column(name = "receipt_number", unique = true, nullable = false)
    private String receiptNumber;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt;

    @Column(name = "cashier_username", nullable = false)
    private String cashierUsername;

    @Column(name = "total_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal totalAmount;

    @Enumerated(EnumType.STRING)
    @Column(name = "customer_type", length = 20)
    private CustomerType customerType;

    @Column(name = "id_or_card_number", length = 100)
    private String idOrCardNumber;

    @Column(name = "loyalty_card_number", length = 30)
    private String loyaltyCardNumber;

    @Column(name = "vatable_sales", precision = 12, scale = 2)
    private BigDecimal vatableSales;

    @Column(name = "vat_amount", precision = 12, scale = 2)
    private BigDecimal vatAmount;

    @Column(name = "discount_amount", precision = 12, scale = 2)
    private BigDecimal discountAmount;

    @Column(name = "points_earned", precision = 12, scale = 2)
    private BigDecimal pointsEarned;

    @Column(name = "points_redeemed", precision = 12, scale = 2)
    private BigDecimal pointsRedeemed;

    @Column(name = "cash_tendered", nullable = false, precision = 12, scale = 2)
    private BigDecimal cashTendered;

    @Column(name = "change_amount", nullable = false, precision = 12, scale = 2)
    private BigDecimal changeAmount;

    @OneToMany(mappedBy = "sale", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<SaleItem> items = new ArrayList<>();

    public Sale() {}

    public void addItem(SaleItem item) {
        items.add(item);
        item.setSale(this);
    }

    public Long getId() { 
        return id; 
    }
    
    public void setId(Long id) { this.id = id; }
    public String getReceiptNumber() { return receiptNumber; }
    public void setReceiptNumber(String receiptNumber) { this.receiptNumber = receiptNumber; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public String getCashierUsername() { return cashierUsername; }
    public void setCashierUsername(String cashierUsername) { this.cashierUsername = cashierUsername; }
    public BigDecimal getTotalAmount() { return totalAmount; }
    public void setTotalAmount(BigDecimal totalAmount) { this.totalAmount = totalAmount; }
    public CustomerType getCustomerType() {
        return customerType == null ? CustomerType.REGULAR : customerType;
    }
    public void setCustomerType(CustomerType customerType) { this.customerType = customerType; }
    public String getIdOrCardNumber() { return idOrCardNumber; }
    public void setIdOrCardNumber(String idOrCardNumber) { this.idOrCardNumber = idOrCardNumber; }
    public String getLoyaltyCardNumber() { return loyaltyCardNumber; }
    public void setLoyaltyCardNumber(String loyaltyCardNumber) { this.loyaltyCardNumber = loyaltyCardNumber; }
    public BigDecimal getVatableSales() {
        if (vatableSales != null) {
            return vatableSales;
        }
        return totalAmount == null
                ? BigDecimal.ZERO.setScale(2)
                : totalAmount.divide(new BigDecimal("1.12"), 2, java.math.RoundingMode.HALF_UP);
    }
    public void setVatableSales(BigDecimal vatableSales) { this.vatableSales = vatableSales; }
    public BigDecimal getVatAmount() {
        if (vatAmount != null) {
            return vatAmount;
        }
        return getCustomerType() == CustomerType.SENIOR_PWD || totalAmount == null
                ? BigDecimal.ZERO.setScale(2)
                : totalAmount.subtract(getVatableSales()).setScale(2, java.math.RoundingMode.HALF_UP);
    }
    public void setVatAmount(BigDecimal vatAmount) { this.vatAmount = vatAmount; }
    public BigDecimal getDiscountAmount() {
        return discountAmount == null ? BigDecimal.ZERO.setScale(2) : discountAmount;
    }
    public void setDiscountAmount(BigDecimal discountAmount) { this.discountAmount = discountAmount; }
    public BigDecimal getPointsEarned() {
        return pointsEarned == null ? BigDecimal.ZERO.setScale(2) : pointsEarned;
    }
    public void setPointsEarned(BigDecimal pointsEarned) { this.pointsEarned = pointsEarned; }
    public BigDecimal getPointsRedeemed() {
        return pointsRedeemed == null ? BigDecimal.ZERO.setScale(2) : pointsRedeemed;
    }
    public void setPointsRedeemed(BigDecimal pointsRedeemed) { this.pointsRedeemed = pointsRedeemed; }
    public BigDecimal getCashTendered() { return cashTendered; }
    public void setCashTendered(BigDecimal cashTendered) { this.cashTendered = cashTendered; }
    public BigDecimal getChangeAmount() { return changeAmount; }
    public void setChangeAmount(BigDecimal changeAmount) { this.changeAmount = changeAmount; }
    public List<SaleItem> getItems() { return items; }
    public void setItems(List<SaleItem> items) { this.items = items; }
    public String getFormattedCreatedAt() {
        return createdAt == null ? "Not available" : createdAt.format(DISPLAY_DATE);
    }
}
