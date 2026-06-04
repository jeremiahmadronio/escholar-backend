package egov.scholarship.escholar.admin.service;

import egov.scholarship.escholar.admin.dto.AdminSystemHealthResponse;
import egov.scholarship.escholar.admin.dto.AdminSystemHealthResponse.ComponentCheck;
import egov.scholarship.escholar.admin.dto.AdminSystemHealthResponse.MemoryCheck;
import egov.scholarship.escholar.admin.dto.AdminSystemHealthResponse.StorageCheck;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.lang.management.ManagementFactory;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;

/**
 * Checks live database connectivity, upload storage writability, JVM memory, mail config, and uptime.
 */
@Service
@RequiredArgsConstructor
public class AdminSystemHealthService {

    private static final long MB = 1024L * 1024L;

    private final EntityManager entityManager;

    @Value("${app.storage.upload-dir:uploads}")
    private String uploadDir;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    /** Checks database, storage, memory, and mail readiness for the system health endpoint. */
    public AdminSystemHealthResponse checkHealth() {
        ComponentCheck database = checkDatabase();
        StorageCheck storage = checkStorage();
        MemoryCheck memory = checkMemory();
        boolean mailConfigured = mailUsername != null && !mailUsername.isBlank();
        long uptimeSeconds = ManagementFactory.getRuntimeMXBean().getUptime() / 1000L;

        String overallStatus = ("UP".equals(database.status()) && "UP".equals(storage.status()))
                ? "HEALTHY"
                : "DEGRADED";

        return new AdminSystemHealthResponse(
                overallStatus,
                LocalDateTime.now(),
                database,
                storage,
                memory,
                mailConfigured,
                uptimeSeconds
        );
    }

    private ComponentCheck checkDatabase() {
        long startNs = System.nanoTime();
        try {
            entityManager.createNativeQuery("SELECT 1").getSingleResult();
            long latencyMs = Math.max(1L, (System.nanoTime() - startNs) / 1_000_000L);
            return new ComponentCheck("UP", latencyMs, "PostgreSQL connected");
        } catch (Exception ex) {
            long latencyMs = Math.max(0L, (System.nanoTime() - startNs) / 1_000_000L);
            return new ComponentCheck("DOWN", latencyMs, "Database unreachable");
        }
    }

    private StorageCheck checkStorage() {
        try {
            Path path = Paths.get(uploadDir).toAbsolutePath().normalize();
            boolean ready = Files.exists(path) && Files.isDirectory(path) && Files.isWritable(path);
            FileStore store = Files.getFileStore(path);
            long freeMb = store.getUsableSpace() / MB;
            long totalMb = store.getTotalSpace() / MB;
            return new StorageCheck(
                    ready ? "UP" : "DOWN",
                    freeMb,
                    totalMb,
                    ready ? "Upload directory writable" : "Upload directory unavailable"
            );
        } catch (Exception ex) {
            return new StorageCheck("DOWN", 0L, 0L, "Storage check failed");
        }
    }

    private MemoryCheck checkMemory() {
        Runtime runtime = Runtime.getRuntime();
        long usedBytes = runtime.totalMemory() - runtime.freeMemory();
        long maxBytes = runtime.maxMemory();
        long usedMb = Math.max(1L, usedBytes / MB);
        long maxMb = Math.max(1L, maxBytes / MB);
        double usagePercent = Math.round((usedBytes * 1000.0) / maxBytes) / 10.0;
        return new MemoryCheck(usedMb, maxMb, usagePercent);
    }
}
