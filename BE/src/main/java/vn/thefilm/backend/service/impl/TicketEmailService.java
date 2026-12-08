package vn.thefilm.backend.service.impl;

import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.stream.Collectors;

import jakarta.mail.internet.MimeMessage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

import vn.thefilm.backend.dto.OrderResponse;
import vn.thefilm.backend.dto.TicketResponse;
import vn.thefilm.backend.entity.AppUserEntity;
import vn.thefilm.backend.entity.SalesOrderEntity;
import vn.thefilm.backend.repository.AppUserRepository;
import vn.thefilm.backend.service.TicketPdfService;

@Service
public class TicketEmailService {
    private static final Logger log = LoggerFactory.getLogger(TicketEmailService.class);
    private static final DateTimeFormatter VN_TIME = DateTimeFormatter.ofPattern("HH:mm dd/MM/yyyy")
            .withZone(ZoneId.of("Asia/Ho_Chi_Minh"));

    private final JavaMailSender mailSender;
    private final TicketPdfService ticketPdfService;
    private final AppUserRepository appUsers;
    private final String fromAddress;

    public TicketEmailService(
            JavaMailSender mailSender,
            TicketPdfService ticketPdfService,
            AppUserRepository appUsers,
            @Value("${app.mail.from:no-reply@thefilm.vn}") String fromAddress) {
        this.mailSender = mailSender;
        this.ticketPdfService = ticketPdfService;
        this.appUsers = appUsers;
        this.fromAddress = fromAddress;
    }

    public void sendIssuedTicketsAsync(SalesOrderEntity order, OrderResponse orderResponse) {
        if (order == null || orderResponse == null || orderResponse.tickets() == null || orderResponse.tickets().isEmpty()) {
            return;
        }
        String recipientEmail = trimOrNull(order.getGuestEmail());
        String recipientName = trimOrNull(order.getGuestName());
        if ((recipientEmail == null || recipientName == null) && order.getAppUserId() != null) {
            AppUserEntity user = appUsers.findById(order.getAppUserId()).orElse(null);
            if (user != null) {
                if (recipientEmail == null) recipientEmail = trimOrNull(user.getEmail());
                if (recipientName == null) recipientName = trimOrNull(user.getDisplayName());
            }
        }
        if (recipientEmail == null) {
            log.debug("Bo qua gui email ve cho don {} vi khong co email khach hang.", orderResponse.orderCode());
            return;
        }

        byte[] pdfBytes;
        try {
            pdfBytes = ticketPdfService.renderOrderTicketPdf(orderResponse);
        } catch (Exception ex) {
            log.warn("Khong tao duoc PDF ve de gui mail cho don {}: {}", orderResponse.orderCode(), ex.getMessage());
            return;
        }

        TicketResponse first = orderResponse.tickets().get(0);
        String seats = orderResponse.tickets().stream()
                .map(TicketResponse::seatLabel)
                .filter(s -> s != null && !s.isBlank())
                .collect(Collectors.joining(", "));
        String showtime = first.screeningStartsAt() != null ? VN_TIME.format(first.screeningStartsAt()) : "";
        String totalFormatted = NumberFormat.getNumberInstance(Locale.forLanguageTag("vi-VN"))
                .format(orderResponse.total()) + " đ";

        String finalTo = recipientEmail;
        String finalName = recipientName != null ? recipientName : "Quý khách";
        String orderCode = orderResponse.orderCode();

        CompletableFuture.runAsync(() -> {
            try {
                MimeMessage mime = mailSender.createMimeMessage();
                MimeMessageHelper helper = new MimeMessageHelper(mime, true, "UTF-8");
                helper.setFrom(fromAddress);
                helper.setTo(finalTo);
                helper.setSubject("[THEFILM] Vé điện tử đơn hàng #" + orderCode + " - " + first.filmTitle());
                helper.setText(buildHtmlBody(finalName, orderCode, first, seats, showtime, totalFormatted), true);
                helper.addAttachment("ve-" + orderCode + ".pdf", new ByteArrayResource(pdfBytes), "application/pdf");
                mailSender.send(mime);
                log.info("Da gui email ve dien tu don {} toi {}", orderCode, finalTo);
            } catch (Exception ex) {
                log.warn("Khong gui duoc email ve don {} toi {}: {}", orderCode, finalTo, ex.getMessage());
            }
        });
    }

    private String buildHtmlBody(String name, String orderCode, TicketResponse first,
            String seats, String showtime, String totalFormatted) {
        return """
                <div style="font-family: Arial, sans-serif; max-width: 560px; margin: 0 auto; color: #1f2b43; border: 1px solid #e5e9f0; border-radius: 12px; overflow: hidden;">
                  <div style="background: #17243d; color: #ffffff; padding: 20px 24px;">
                    <div style="font-size: 11px; letter-spacing: 1px; color: #f3c15a; font-weight: bold;">VÉ ĐIỆN TỬ THEFILM</div>
                    <h2 style="margin: 6px 0 0; font-size: 20px;">%s</h2>
                  </div>
                  <div style="padding: 20px 24px; background: #ffffff;">
                    <p style="margin-top: 0;">Xin chào <strong>%s</strong>,</p>
                    <p>Cảm ơn bạn đã đặt vé tại <strong>THEFILM</strong>. Thông tin vé của bạn:</p>
                    <table style="width: 100%%; border-collapse: collapse; font-size: 14px; margin: 14px 0;">
                      <tr><td style="padding: 6px 0; color: #667187;">Mã đơn hàng</td><td style="padding: 6px 0; font-weight: bold; text-align: right;">%s</td></tr>
                      <tr><td style="padding: 6px 0; color: #667187;">Rạp chiếu</td><td style="padding: 6px 0; font-weight: bold; text-align: right;">%s</td></tr>
                      <tr><td style="padding: 6px 0; color: #667187;">Phòng chiếu</td><td style="padding: 6px 0; font-weight: bold; text-align: right;">%s</td></tr>
                      <tr><td style="padding: 6px 0; color: #667187;">Suất chiếu</td><td style="padding: 6px 0; font-weight: bold; text-align: right;">%s</td></tr>
                      <tr><td style="padding: 6px 0; color: #667187;">Ghế đã chọn</td><td style="padding: 6px 0; font-weight: bold; color: #c90e29; text-align: right;">%s</td></tr>
                      <tr><td style="padding: 6px 0; color: #667187;">Tổng thanh toán</td><td style="padding: 6px 0; font-weight: bold; text-align: right;">%s</td></tr>
                    </table>
                    <p style="margin: 16px 0 0; padding: 12px; background: #fff9eb; border-radius: 8px; color: #7c5206; font-size: 13px;">
                      File <strong>ve-%s.pdf</strong> kèm mã QR đã được đính kèm trong email này. Bạn vui lòng xuất trình mã QR tại cửa vào phòng chiếu hoặc quầy vé tự động.
                    </p>
                  </div>
                </div>
                """.formatted(
                escapeHtml(first.filmTitle()),
                escapeHtml(name),
                escapeHtml(orderCode),
                escapeHtml(first.cinemaName()),
                escapeHtml(first.roomName()),
                escapeHtml(showtime),
                escapeHtml(seats),
                escapeHtml(totalFormatted),
                escapeHtml(orderCode)
        );
    }

    private static String escapeHtml(String s) {
        if (s == null) return "";
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private static String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
