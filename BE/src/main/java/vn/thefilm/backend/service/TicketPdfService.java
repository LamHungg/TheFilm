package vn.thefilm.backend.service;

import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import javax.imageio.ImageIO;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.lowagie.text.Document;
import com.lowagie.text.Image;
import com.lowagie.text.Rectangle;
import com.lowagie.text.pdf.BaseFont;
import com.lowagie.text.pdf.PdfContentByte;
import com.lowagie.text.pdf.PdfWriter;
import org.springframework.stereotype.Service;

import vn.thefilm.backend.dto.OrderResponse;
import vn.thefilm.backend.dto.TicketResponse;

/** Generates an exact ticket-proportioned single-page PDF (no A4 margins or browser chrome). */
@Service
public class TicketPdfService {

    private static final float PAGE_WIDTH = 468f;
    private static final float PAGE_HEIGHT = 410f;
    private static final float STUB_HEIGHT = 136f;

    private static final Color NAVY = new Color(0x1A, 0x2C, 0x50);
    private static final Color GOLD = new Color(0xF2, 0xC4, 0x6F);
    private static final Color MUTED = new Color(0x9D, 0xA8, 0xBE);
    private static final Color STUB_YELLOW = new Color(0xFA, 0xD7, 0x82);
    private static final Color STUB_TEXT = new Color(0x41, 0x4A, 0x62);
    private static final Color WHITE = Color.WHITE;

    private static final ZoneId VN_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private static final DateTimeFormatter SHOWTIME_FMT = DateTimeFormatter.ofPattern("HH:mm · dd/MM/yyyy");

    public byte[] renderOrderTicketPdf(OrderResponse order) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Document document = new Document(new Rectangle(PAGE_WIDTH, PAGE_HEIGHT), 0, 0, 0, 0);
            PdfWriter writer = PdfWriter.getInstance(document, out);
            document.open();

            PdfContentByte cb = writer.getDirectContent();
            BaseFont regular = loadFont(false);
            BaseFont bold = loadFont(true);

            // 1. Navy Top Background
            cb.saveState();
            cb.setColorFill(NAVY);
            cb.rectangle(0, STUB_HEIGHT, PAGE_WIDTH, PAGE_HEIGHT - STUB_HEIGHT);
            cb.fill();
            cb.restoreState();

            // 2. Yellow Bottom Stub Background
            cb.saveState();
            cb.setColorFill(STUB_YELLOW);
            cb.rectangle(0, 0, PAGE_WIDTH, STUB_HEIGHT);
            cb.fill();
            cb.restoreState();

            // Scalloped perforations along the bottom edge
            cb.saveState();
            cb.setColorFill(WHITE);
            for (float x = 18f; x < PAGE_WIDTH - 10f; x += 26f) {
                cb.circle(x, 0f, 6.5f);
                cb.fill();
            }
            cb.restoreState();

            List<TicketResponse> tickets = order.tickets() == null ? List.of() : order.tickets();
            TicketResponse first = tickets.isEmpty() ? null : tickets.get(0);

            String filmTitle = first != null && first.filmTitle() != null ? first.filmTitle() : "Vé xem phim THEFILM";
            String cinemaName = first != null && first.cinemaName() != null ? first.cinemaName() : "Rạp THEFILM";
            String roomName = first != null && first.roomName() != null ? first.roomName() : "Phòng chiếu";
            String showtimeText = first != null && first.screeningStartsAt() != null
                    ? first.screeningStartsAt().atZoneSameInstant(VN_ZONE).format(SHOWTIME_FMT)
                    : "—";
            String seatText = tickets.isEmpty()
                    ? "—"
                    : tickets.stream().map(TicketResponse::seatLabel).collect(Collectors.joining(", "));
            String fnbText = order.lines() == null ? "" : order.lines().stream()
                    .filter(l -> l.seatType() == null || l.seatType().isBlank())
                    .map(l -> l.item() + " (x" + l.quantity() + ")")
                    .collect(Collectors.joining(", "));
            String totalText = formatVnd(order.total());

            // 3. Navy Header & Title
            float leftX = 28f;
            float rightX = 250f;
            drawText(cb, regular, 9.5f, MUTED, leftX, PAGE_HEIGHT - 32f, "VÉ ĐIỆN TỬ THEFILM");
            drawText(cb, bold, 17f, GOLD, leftX, PAGE_HEIGHT - 54f, truncate(filmTitle, 44));

            // Hairline separator
            cb.saveState();
            cb.setColorStroke(new Color(0x33, 0x47, 0x6E));
            cb.setLineWidth(0.8f);
            cb.moveTo(leftX, PAGE_HEIGHT - 68f);
            cb.lineTo(PAGE_WIDTH - 28f, PAGE_HEIGHT - 68f);
            cb.stroke();
            cb.restoreState();

            // 4. Two-Column Spec Grid
            float row1Y = PAGE_HEIGHT - 92f;
            drawLabelValue(cb, regular, bold, leftX, row1Y, "Mã đơn hàng", order.orderCode(), WHITE);
            drawLabelValue(cb, regular, bold, rightX, row1Y, "Rạp chiếu", truncate(cinemaName, 28), WHITE);

            float row2Y = row1Y - 40f;
            drawLabelValue(cb, regular, bold, leftX, row2Y, "Phòng chiếu", truncate(roomName, 26), WHITE);
            drawLabelValue(cb, regular, bold, rightX, row2Y, "Suất chiếu", showtimeText, WHITE);

            float row3Y = row2Y - 40f;
            drawLabelValue(cb, regular, bold, leftX, row3Y, "Ghế đã chọn", truncate(seatText, 28), GOLD);
            if (!fnbText.isBlank()) {
                drawLabelValue(cb, regular, bold, rightX, row3Y, "Bắp nước", truncate(fnbText, 28), WHITE);
            }

            float row4Y = row3Y - 40f;
            drawLabelValue(cb, regular, bold, leftX, row4Y, "Tổng thanh toán", totalText, GOLD);

            // 5. Stub Bottom (Mã lấy vé + Tip + QR Code)
            drawText(cb, regular, 9.5f, STUB_TEXT, leftX, STUB_HEIGHT - 30f, "MÃ LẤY VÉ");
            drawText(cb, bold, 16.5f, NAVY, leftX, STUB_HEIGHT - 53f, order.orderCode());
            drawText(cb, regular, 9f, STUB_TEXT, leftX, STUB_HEIGHT - 74f,
                    "Quét mã QR tại cửa vào phòng chiếu hoặc quầy in vé tự động");
            if (tickets.size() > 1) {
                String allNums = tickets.stream()
                        .map(t -> t.ticketNumber() + " (" + t.seatLabel() + ")")
                        .collect(Collectors.joining(", "));
                drawText(cb, regular, 7.8f, STUB_TEXT, leftX, STUB_HEIGHT - 90f, truncate(allNums, 58));
            }

            String qrPayload = first != null && first.qrData() != null && !first.qrData().isBlank()
                    ? first.qrData()
                    : order.orderCode();
            byte[] qrPng = generateQrPng(qrPayload, 240);
            float qrBoxSize = 94f;
            float qrX = PAGE_WIDTH - 28f - qrBoxSize;
            float qrY = (STUB_HEIGHT - qrBoxSize) / 2f + 6f;

            cb.saveState();
            cb.setColorFill(WHITE);
            cb.setColorStroke(new Color(0x1E, 0x29, 0x3B));
            cb.setLineWidth(1.2f);
            cb.roundRectangle(qrX, qrY, qrBoxSize, qrBoxSize, 6f);
            cb.fillStroke();
            cb.restoreState();

            Image qrImage = Image.getInstance(qrPng);
            qrImage.setAbsolutePosition(qrX + 5f, qrY + 5f);
            qrImage.scaleAbsolute(qrBoxSize - 10f, qrBoxSize - 10f);
            cb.addImage(qrImage);

            if (first != null && first.ticketNumber() != null) {
                drawText(cb, bold, 6.5f, NAVY, qrX + 2f, qrY - 10f, truncate(first.ticketNumber(), 22));
            }

            document.close();
            return out.toByteArray();
        } catch (Exception ex) {
            throw new IllegalStateException("Không thể tạo file PDF vé.", ex);
        }
    }

    private void drawLabelValue(PdfContentByte cb, BaseFont regular, BaseFont bold,
            float x, float y, String label, String value, Color valueColor) {
        drawText(cb, regular, 8.8f, MUTED, x, y, label);
        drawText(cb, bold, 11f, valueColor, x, y - 14f, value == null ? "—" : value);
    }

    private void drawText(PdfContentByte cb, BaseFont font, float size, Color color,
            float x, float y, String text) {
        cb.saveState();
        cb.beginText();
        cb.setFontAndSize(font, size);
        cb.setColorFill(color);
        cb.setTextMatrix(x, y);
        cb.showText(text == null ? "" : text);
        cb.endText();
        cb.restoreState();
    }

    private BaseFont loadFont(boolean isBold) throws Exception {
        String[] candidates = isBold
                ? new String[] { "C:/Windows/Fonts/arialbd.ttf", "C:/Windows/Fonts/segoeuib.ttf", "C:/Windows/Fonts/tahomabd.ttf" }
                : new String[] { "C:/Windows/Fonts/arial.ttf", "C:/Windows/Fonts/segoeui.ttf", "C:/Windows/Fonts/tahoma.ttf" };
        for (String path : candidates) {
            File f = new File(path);
            if (f.exists()) {
                return BaseFont.createFont(path, BaseFont.IDENTITY_H, BaseFont.EMBEDDED);
            }
        }
        return BaseFont.createFont(isBold ? BaseFont.HELVETICA_BOLD : BaseFont.HELVETICA,
                BaseFont.CP1252, BaseFont.NOT_EMBEDDED);
    }

    private byte[] generateQrPng(String data, int size) throws Exception {
        Map<EncodeHintType, Object> hints = new EnumMap<>(EncodeHintType.class);
        hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
        hints.put(EncodeHintType.MARGIN, 1);
        BitMatrix matrix = new QRCodeWriter().encode(data, BarcodeFormat.QR_CODE, size, size, hints);
        BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int x = 0; x < size; x++) {
            for (int y = 0; y < size; y++) {
                image.setRGB(x, y, matrix.get(x, y) ? 0x000000 : 0xFFFFFF);
            }
        }
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", baos);
            return baos.toByteArray();
        }
    }

    private String formatVnd(BigDecimal amount) {
        if (amount == null) return "0 ₫";
        NumberFormat nf = NumberFormat.getIntegerInstance(Locale.forLanguageTag("vi-VN"));
        return nf.format(amount.longValue()) + " ₫";
    }

    private String truncate(String s, int max) {
        if (s == null) return "";
        return s.length() <= max ? s : s.substring(0, max - 1) + "…";
    }
}
