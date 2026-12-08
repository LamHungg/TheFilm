package vn.thefilm.backend.service.impl;

import java.security.SecureRandom;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import vn.thefilm.backend.service.PasswordResetService;

@Service
public class PasswordResetServiceImpl implements PasswordResetService {
    private static final int MAX_ATTEMPTS = 5;

    private final JdbcTemplate jdbc;
    private final PasswordEncoder passwordEncoder;
    private final JavaMailSender mailSender;
    private final SecureRandom random = new SecureRandom();
    private final String fromAddress;

    public PasswordResetServiceImpl(
            JdbcTemplate jdbc,
            PasswordEncoder passwordEncoder,
            JavaMailSender mailSender,
            @Value("${app.mail.from:no-reply@thefilm.vn}") String fromAddress) {
        this.jdbc = jdbc;
        this.passwordEncoder = passwordEncoder;
        this.mailSender = mailSender;
        this.fromAddress = fromAddress;
    }

    @Override
    @Transactional
    public void issueCode(long appUserId, String email, String displayName) {
        Integer recentlySent = jdbc.queryForObject(
                "SELECT COUNT(*) FROM password_reset_challenge "
                        + "WHERE app_user_id = ? AND created_at > SYSTIMESTAMP - INTERVAL '60' SECOND",
                Integer.class, appUserId);
        if (recentlySent != null && recentlySent > 0) {
            throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "Vui lòng đợi 60 giây trước khi yêu cầu mã đặt lại mật khẩu mới.");
        }

        String code = "%06d".formatted(random.nextInt(1_000_000));
        jdbc.update("DELETE FROM password_reset_challenge WHERE app_user_id = ?", appUserId);
        jdbc.update(
                "INSERT INTO password_reset_challenge "
                        + "(app_user_id, code_hash, expires_at, attempts, created_at) "
                        + "VALUES (?, ?, SYSTIMESTAMP + INTERVAL '10' MINUTE, 0, SYSTIMESTAMP)",
                appUserId, passwordEncoder.encode(code));

        SimpleMailMessage message = new SimpleMailMessage();
        message.setFrom(fromAddress);
        message.setTo(email);
        message.setSubject("Đặt lại mật khẩu THEFILM");
        message.setText("Xin chào " + (displayName == null ? "bạn" : displayName) + ",\n\n"
                + "Mã xác minh đặt lại mật khẩu THEFILM của bạn là: " + code + "\n"
                + "Mã có hiệu lực trong 10 phút và chỉ dùng được một lần.\n\n"
                + "Nếu bạn không yêu cầu đặt lại mật khẩu, vui lòng bỏ qua email này.");
        mailSender.send(message);
    }

    @Override
    @Transactional
    public boolean verifyCodeOnly(long appUserId, String code) {
        return checkCode(appUserId, code, false);
    }

    @Override
    @Transactional
    public boolean verifyAndConsumeCode(long appUserId, String code) {
        return checkCode(appUserId, code, true);
    }

    private boolean checkCode(long appUserId, String code, boolean consume) {
        var rows = jdbc.query(
                "SELECT code_hash, attempts, "
                        + "CASE WHEN expires_at > SYSTIMESTAMP THEN 1 ELSE 0 END AS not_expired "
                        + "FROM password_reset_challenge WHERE app_user_id = ? FOR UPDATE",
                (rs, rowNum) -> new ChallengeRow(
                        rs.getString("code_hash"),
                        rs.getInt("attempts"),
                        rs.getInt("not_expired") == 1),
                appUserId);
        if (rows.isEmpty()) return false;

        ChallengeRow challenge = rows.get(0);
        if (!challenge.notExpired() || challenge.attempts() >= MAX_ATTEMPTS) return false;

        if (!passwordEncoder.matches(code, challenge.codeHash())) {
            jdbc.update("UPDATE password_reset_challenge SET attempts = attempts + 1 WHERE app_user_id = ?",
                    appUserId);
            return false;
        }

        if (consume) {
            jdbc.update("DELETE FROM password_reset_challenge WHERE app_user_id = ?", appUserId);
        }
        return true;
    }

    private record ChallengeRow(String codeHash, int attempts, boolean notExpired) { }
}
