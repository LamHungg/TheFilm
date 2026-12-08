package vn.thefilm.backend.controller;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import jakarta.persistence.EntityManager;
import jakarta.persistence.Query;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;
import vn.thefilm.backend.dto.ApiResponse;
import vn.thefilm.backend.dto.AuthResponse;
import vn.thefilm.backend.dto.CustomerProfileDto;
import vn.thefilm.backend.dto.EmailVerificationDtos;
import vn.thefilm.backend.dto.UpdateCustomerProfileRequest;
import vn.thefilm.backend.entity.AppUserEntity;
import vn.thefilm.backend.enums.AppUserStatus;
import vn.thefilm.backend.repository.AppUserRepository;
import vn.thefilm.backend.repository.LocalCredentialRepository;
import vn.thefilm.backend.security.JwtService;
import vn.thefilm.backend.security.TheFilmUserPrincipal;
import vn.thefilm.backend.service.BookingService;
import vn.thefilm.backend.service.CustomerAccountService;
import vn.thefilm.backend.service.EmailVerificationService;
import vn.thefilm.backend.service.impl.CustomerAccountServiceImpl;

class CustomerProfilePhoneAndVerificationTests {

    @Test
    void customerAccountControllerPreservesPhoneAndUsesPersistedEmailVerified() {
        CustomerAccountService accountService = mock(CustomerAccountService.class);
        BookingService bookingService = mock(BookingService.class);
        CustomerAccountController controller = new CustomerAccountController(accountService, bookingService);

        TheFilmUserPrincipal stalePrincipal = new TheFilmUserPrincipal(
                "user@thefilm.vn", "http://localhost:8080/auth", "user@thefilm.vn",
                "user@thefilm.vn", "Dang Hung", 4L, List.of("ROLE_CUSTOMER"), "CUSTOMER", null, false);
        TestingAuthenticationToken auth = new TestingAuthenticationToken(stalePrincipal, null, "ROLE_CUSTOMER");
        auth.setAuthenticated(true);

        CustomerProfileDto dbProfileVerified = new CustomerProfileDto(
                4L, "user@thefilm.vn", "Dang Hung", "0912345678",
                12L, "vi-VN", LocalDate.of(2000, 1, 15), 53L, "STANDARD", true);
        when(accountService.syncOrGetCustomer("http://localhost:8080/auth", "user@thefilm.vn",
                "user@thefilm.vn", "Dang Hung")).thenReturn(dbProfileVerified);

        ApiResponse<CustomerProfileDto> response = controller.getProfile(auth);
        assertEquals("0912345678", response.data().phone());
        assertTrue(response.data().emailVerified());

        UpdateCustomerProfileRequest updateReq = new UpdateCustomerProfileRequest(
                "Dang Hung Updated", "0987654321", 12L, LocalDate.of(2000, 1, 15));
        CustomerProfileDto updatedProfile = new CustomerProfileDto(
                4L, "user@thefilm.vn", "Dang Hung Updated", "0987654321",
                12L, "vi-VN", LocalDate.of(2000, 1, 15), 53L, "STANDARD", true);
        when(accountService.updateProfile(4L, updateReq)).thenReturn(updatedProfile);

        ApiResponse<CustomerProfileDto> updateRes = controller.updateProfile(auth, updateReq);
        assertEquals("0987654321", updateRes.data().phone());
    }

    @Test
    void authControllerMeUsesPersistedEmailVerifiedAndPhone() {
        CustomerAccountService accountService = mock(CustomerAccountService.class);
        AuthController authController = new AuthController(accountService);

        TheFilmUserPrincipal principal = new TheFilmUserPrincipal(
                "sub-4", "http://localhost:8080/auth", "user@thefilm.vn",
                "user@thefilm.vn", "Dang Hung", 4L, List.of("ROLE_CUSTOMER"), "CUSTOMER", null, false);
        TestingAuthenticationToken auth = new TestingAuthenticationToken(principal, null, "ROLE_CUSTOMER");
        auth.setAuthenticated(true);

        when(accountService.getProfile(4L)).thenReturn(new CustomerProfileDto(
                4L, "user@thefilm.vn", "Dang Hung", "0912345678",
                null, "vi-VN", null, 0L, "STANDARD", true));

        ApiResponse<CustomerProfileDto> response = authController.me(auth);
        assertEquals("0912345678", response.data().phone());
        assertTrue(response.data().emailVerified());
    }

    @Test
    void customerAccountServiceUpdatesAndClearsPhoneConditionally() {
        CustomerAccountServiceImpl service = new CustomerAccountServiceImpl();
        EntityManager em = mock(EntityManager.class);
        ReflectionTestUtils.setField(service, "entityManager", em);

        Query userUpdateWithPhone = mock(Query.class);
        lenient().when(userUpdateWithPhone.setParameter(anyString(), any())).thenReturn(userUpdateWithPhone);
        Query userUpdateWithoutPhone = mock(Query.class);
        lenient().when(userUpdateWithoutPhone.setParameter(anyString(), any())).thenReturn(userUpdateWithoutPhone);
        Query profileUpdate = mock(Query.class);
        lenient().when(profileUpdate.setParameter(anyString(), any())).thenReturn(profileUpdate);
        Query profileSelect = mock(Query.class);
        lenient().when(profileSelect.setParameter(anyString(), any())).thenReturn(profileSelect);
        Query orderSumQuery = mock(Query.class);
        lenient().when(orderSumQuery.setParameter(anyString(), any())).thenReturn(orderSumQuery);

        when(em.createNativeQuery("UPDATE app_user SET display_name = :name, phone = :phone, "
                + "updated_at = CURRENT_TIMESTAMP WHERE app_user_id = :id"))
                .thenReturn(userUpdateWithPhone);
        when(em.createNativeQuery("UPDATE app_user SET display_name = :name, updated_at = CURRENT_TIMESTAMP "
                + "WHERE app_user_id = :id"))
                .thenReturn(userUpdateWithoutPhone);
        when(em.createNativeQuery("UPDATE customer_profile SET preferred_cinema_id = :cinema, "
                + "date_of_birth = :dob, updated_at = CURRENT_TIMESTAMP WHERE app_user_id = :id"))
                .thenReturn(profileUpdate);
        when(em.createNativeQuery("SELECT u.app_user_id, u.email, u.display_name, u.phone, "
                + "p.preferred_cinema_id, p.preferred_locale, p.date_of_birth, "
                + "COALESCE(p.loyalty_points, 0), COALESCE(p.member_tier, 'STANDARD'), u.email_verified "
                + "FROM app_user u JOIN customer_profile p ON p.app_user_id = u.app_user_id "
                + "WHERE u.app_user_id = :id"))
                .thenReturn(profileSelect);
        when(em.createNativeQuery("SELECT COALESCE(SUM(total_amount), 0) FROM sales_order "
                + "WHERE app_user_id = :id AND (order_status = 'PAID' OR order_status = 'ISSUED' OR order_status = 'PENDING_PAYMENT')"))
                .thenReturn(orderSumQuery);
        when(orderSumQuery.getResultList()).thenReturn(List.of(0));

        when(profileSelect.getResultList()).thenReturn(List.<Object[]>of(
                new Object[] {4L, "user@thefilm.vn", "Dang Hung", "0912345678", null, "vi-VN", null, 0L, "STANDARD", "N"}));

        CustomerProfileDto res = service.updateProfile(4L,
                new UpdateCustomerProfileRequest("Dang Hung", " 0912345678 ", null, null));
        assertEquals("0912345678", res.phone());
        verify(userUpdateWithPhone).setParameter("phone", "0912345678");

        service.updateProfile(4L, new UpdateCustomerProfileRequest("Dang Hung", "   ", null, null));
        verify(userUpdateWithPhone).setParameter("phone", null);

        service.updateProfile(4L, new UpdateCustomerProfileRequest("Dang Hung", null, null, null));
        verify(userUpdateWithoutPhone).executeUpdate();
    }

    @Test
    void localAuthControllerIssuesAndVerifiesEmailOtpForAnyUnverifiedUser() {
        AppUserRepository appUserRepo = mock(AppUserRepository.class);
        LocalCredentialRepository credRepo = mock(LocalCredentialRepository.class);
        EntityManager em = mock(EntityManager.class);
        PasswordEncoder encoder = mock(PasswordEncoder.class);
        JwtService jwtService = mock(JwtService.class);
        CustomerAccountService accountService = mock(CustomerAccountService.class);
        EmailVerificationService verificationService = mock(EmailVerificationService.class);

        LocalAuthController controller = new LocalAuthController(
                appUserRepo, credRepo, em, encoder, jwtService, accountService, verificationService, "http://localhost:8080/auth");

        AppUserEntity unverified = new AppUserEntity(
                "http://localhost:8080/realms/thefilm", "oidc-4", "Dang Hung",
                "lamhungg05@gmail.com", "0912345678", AppUserStatus.ACTIVE);
        ReflectionTestUtils.setField(unverified, "appUserId", 4L);

        when(appUserRepo.findFirstByEmailIgnoreCase("lamhungg05@gmail.com")).thenReturn(Optional.of(unverified));
        when(appUserRepo.findRoleCodes(4L)).thenReturn(List.of("CUSTOMER"));
        when(verificationService.verifyCode(4L, "123456")).thenReturn(true);
        when(jwtService.generateToken(4L, "lamhungg05@gmail.com", "Dang Hung",
                List.of("ROLE_CUSTOMER"), "CUSTOMER", null, true)).thenReturn("jwt-verified");
        when(jwtService.getExpirationSeconds()).thenReturn(3600L);
        when(accountService.getProfile(4L)).thenReturn(new CustomerProfileDto(
                4L, "lamhungg05@gmail.com", "Dang Hung", "0912345678",
                null, "vi-VN", null, 53L, "STANDARD", true));

        controller.resendVerification(new EmailVerificationDtos.EmailRequest("lamhungg05@gmail.com"));
        verify(verificationService).issueCode(4L, "lamhungg05@gmail.com", "Dang Hung");
        verify(credRepo, never()).findPasswordHash(any());

        ApiResponse<AuthResponse> confirmed = controller.verifyEmail(
                new EmailVerificationDtos.VerifyRequest("lamhungg05@gmail.com", "123456"));
        assertTrue(unverified.isEmailVerified());
        assertTrue(confirmed.data().user().emailVerified());
        assertEquals("0912345678", confirmed.data().user().phone());
    }

    @Test
    void updateProfileRequestValidatesPhoneFormat() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertTrue(validator.validate(new UpdateCustomerProfileRequest("Dang Hung", "0912345678", null, null)).isEmpty());
        assertTrue(validator.validate(new UpdateCustomerProfileRequest("Dang Hung", "+84 912-345-678", null, null)).isEmpty());
        assertTrue(validator.validate(new UpdateCustomerProfileRequest("Dang Hung", "", null, null)).isEmpty());
        assertTrue(validator.validate(new UpdateCustomerProfileRequest("Dang Hung", null, null, null)).isEmpty());

        assertFalse(validator.validate(new UpdateCustomerProfileRequest("Dang Hung", "abc", null, null)).isEmpty());
    }
}
