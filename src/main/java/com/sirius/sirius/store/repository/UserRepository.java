package com.sirius.sirius.store.repository;

import com.sirius.sirius.store.entity.UserEntity;
import com.sirius.sirius.store.enums.Role;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import jakarta.persistence.LockModeType;

import java.util.Optional;
import java.util.List;

public interface UserRepository extends JpaRepository<UserEntity, Long> {

    @EntityGraph(attributePaths = "hotel")
    Optional<UserEntity> findByEmailIgnoreCase(String email);

    @EntityGraph(attributePaths = {"hotel", "permissions"})
    Optional<UserEntity> findWithHotelAndPermissionsByEmailIgnoreCase(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserEntity user where lower(user.email) = lower(:email)")
    Optional<UserEntity> findByEmailIgnoreCaseForUpdate(@Param("email") String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserEntity user where user.id = :id")
    Optional<UserEntity> findByIdForUpdate(@Param("id") Long id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserEntity user where user.role = :role and user.enabled = true order by user.id")
    List<UserEntity> findEnabledUsersByRoleForUpdate(@Param("role") Role role);

    boolean existsByRole(Role role);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select user from UserEntity user where user.hotel.id = :hotelId and user.role = :role and user.enabled = true order by user.id")
    List<UserEntity> findEnabledUsersByRoleAndHotelIdForUpdate(@Param("role") Role role, @Param("hotelId") Long hotelId);

    boolean existsByHotelId(Long hotelId);

    List<UserEntity> findAllByHotel_Id(Long hotelId);

    List<UserEntity> findAllByHotel_IdAndRoleNot(Long hotelId, Role role);

    List<UserEntity> findAllByRole(Role role);
}
