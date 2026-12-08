package vn.thefilm.backend.service;

public interface PasswordResetService {
    void issueCode(long appUserId, String email, String displayName);

    boolean verifyCodeOnly(long appUserId, String code);

    boolean verifyAndConsumeCode(long appUserId, String code);
}
