package com.grocerypos.repository;

import com.grocerypos.model.LoyaltyMember;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface LoyaltyMemberRepository extends JpaRepository<LoyaltyMember, Long> {

    Optional<LoyaltyMember> findByCardNumber(String cardNumber);

    boolean existsByCardNumber(String cardNumber);

    List<LoyaltyMember> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select member from LoyaltyMember member where member.cardNumber = :cardNumber")
    Optional<LoyaltyMember> findByCardNumberForUpdate(@Param("cardNumber") String cardNumber);
}
