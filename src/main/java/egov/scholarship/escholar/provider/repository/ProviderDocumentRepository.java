package egov.scholarship.escholar.provider.repository;

import egov.scholarship.escholar.provider.model.ProviderDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/** Repository for managing active verification documents uploaded for providers. */
@Repository
public interface ProviderDocumentRepository extends JpaRepository<ProviderDocument, Long> {

    /** Returns non-deleted documents for a provider, ordered newest first. */
    @Query("""
            SELECT d FROM ProviderDocument d
            WHERE d.provider.userId = :providerId
              AND d.deletedAt IS NULL
            ORDER BY d.uploadedAt DESC
            """)
    List<ProviderDocument> findAllActiveByProviderId(@Param("providerId") Long providerId);

    /** Batch-loads non-deleted documents for multiple providers. */
    @Query("""
            SELECT d FROM ProviderDocument d
            JOIN FETCH d.provider p
            WHERE p.userId IN :providerIds
              AND d.deletedAt IS NULL
            ORDER BY d.uploadedAt DESC
            """)
    List<ProviderDocument> findAllActiveByProviderIds(@Param("providerIds") List<Long> providerIds);

    /** Finds a single non-deleted document owned by the given provider. */
    @Query("""
            SELECT d FROM ProviderDocument d
            WHERE d.id = :docId
              AND d.provider.userId = :providerId
              AND d.deletedAt IS NULL
            """)
    Optional<ProviderDocument> findActiveByIdAndProviderId(
            @Param("docId") Long docId,
            @Param("providerId") Long providerId
    );
}
