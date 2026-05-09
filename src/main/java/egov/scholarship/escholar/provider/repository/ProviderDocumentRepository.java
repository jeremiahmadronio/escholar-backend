package egov.scholarship.escholar.provider.repository;

import egov.scholarship.escholar.provider.model.ProviderDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ProviderDocumentRepository extends JpaRepository<ProviderDocument, Long> {

    @Query("""
            SELECT d FROM ProviderDocument d
            WHERE d.provider.userId = :providerId
              AND d.deletedAt IS NULL
            ORDER BY d.uploadedAt DESC
            """)
    List<ProviderDocument> findAllActiveByProviderId(@Param("providerId") Long providerId);

    @Query("""
            SELECT d FROM ProviderDocument d
            JOIN FETCH d.provider p
            WHERE p.userId IN :providerIds
              AND d.deletedAt IS NULL
            ORDER BY d.uploadedAt DESC
            """)
    List<ProviderDocument> findAllActiveByProviderIds(@Param("providerIds") List<Long> providerIds);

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
