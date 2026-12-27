package ua.obs.document.infrastructure.persistence;

import jakarta.persistence.LockModeType;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

interface SpringDocumentRepository extends JpaRepository<DocumentEntity, UUID> {
    Optional<DocumentEntity> findByClientIdAndId(UUID clientId, UUID id);
    Optional<DocumentEntity> findByClientIdAndIdempotencyKey(UUID clientId, String key);
    Optional<DocumentEntity> findByClientIdAndApplicationIdAndApplicationRevision(UUID clientId, UUID applicationId, long revision);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from DocumentEntity d where d.clientId = :clientId and d.id = :id")
    Optional<DocumentEntity> lock(@Param("clientId") UUID clientId, @Param("id") UUID id);
}
