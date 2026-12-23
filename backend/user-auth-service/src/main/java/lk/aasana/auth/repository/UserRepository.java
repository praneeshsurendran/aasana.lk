package lk.aasana.auth.repository;

import jakarta.persistence.LockModeType;
import lk.aasana.auth.entity.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public interface UserRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from UserAccount account where account.id = :id")
    Optional<UserAccount> findByIdForUpdate(UUID id);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from UserAccount account where account.providerId = :providerId")
    Optional<UserAccount> findByProviderIdForUpdate(String providerId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select account from UserAccount account where account.email = :email")
    Optional<UserAccount> findByEmailForUpdate(String email);

    @Modifying
    @Query(value = """
            INSERT INTO users (id, email, password_hash, full_name, avatar_url, auth_provider, provider_id, created_at, updated_at)
            VALUES (:id, :email, :passwordHash, :fullName, :avatarUrl, :provider, :providerId, :now, :now)
            ON CONFLICT DO NOTHING
            """, nativeQuery = true)
    int insert(UUID id, String email, String passwordHash, String fullName, String avatarUrl,
               String provider, String providerId, Instant now);
}
