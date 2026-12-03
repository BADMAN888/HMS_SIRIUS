package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.UserInvitationEntity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface UserInvitationRepository extends JpaRepository<UserInvitationEntity, Long> {
    Optional<UserInvitationEntity> findByTokenHash(String tokenHash);
    List<UserInvitationEntity> findAllByHotelIdOrderByCreatedAtDesc(Long hotelId);
}