package vn.thefilm.backend.repository;

import java.util.List;
import java.util.Optional;

import org.springframework.context.annotation.Profile;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/** Stores only BCrypt password hashes for database-backed customer authentication. */
@Repository
@Profile({"local", "oracle"})
public class LocalCredentialRepository {

    private final JdbcTemplate jdbcTemplate;

    public LocalCredentialRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void save(Long appUserId, String passwordHash) {
        jdbcTemplate.update(
                "INSERT INTO local_credential (app_user_id, password_hash) VALUES (?, ?)",
                appUserId, passwordHash);
    }

    public Optional<String> findPasswordHash(Long appUserId) {
        List<String> hashes = jdbcTemplate.queryForList(
                "SELECT password_hash FROM local_credential WHERE app_user_id = ?",
                String.class, appUserId);
        return hashes.stream().findFirst();
    }

    public void upsertPasswordHash(Long appUserId, String passwordHash) {
        int updated = jdbcTemplate.update(
                "UPDATE local_credential SET password_hash = ? WHERE app_user_id = ?",
                passwordHash, appUserId);
        if (updated == 0) {
            save(appUserId, passwordHash);
        }
    }
}
