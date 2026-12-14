package vn.iotstar.baitapweb10.service;

import jakarta.mail.internet.InternetAddress;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;
import vn.iotstar.baitapweb10.entity.OtpPurpose;
import vn.iotstar.baitapweb10.exception.ApiException;

import java.nio.charset.StandardCharsets;

@Slf4j
@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    @Value("${spring.mail.username:}")
    private String mailUsername;

    @Value("${spring.mail.password:}")
    private String mailPassword;

    @Value("${app.mail.from-name:Vaulta}")
    private String fromName;

    public void sendOtpEmail(String toEmail, String recipientName, String otpCode, OtpPurpose purpose) {
        if (mailUsername == null || mailUsername.isBlank() || mailPassword == null || mailPassword.isBlank()) {
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    "MAIL_NOT_CONFIGURED",
                    "Dịch vụ gửi email chưa được cấu hình. Vui lòng kiểm tra spring.mail.username và spring.mail.password trong application-local.properties."
            );
        }

        String subject = purpose == OtpPurpose.VERIFY_EMAIL
                ? "Vaulta — Mã xác thực tài khoản của bạn"
                : "Vaulta — Mã xác nhận đặt lại mật khẩu";

        String heading = purpose == OtpPurpose.VERIFY_EMAIL
                ? "Xác thực địa chỉ email"
                : "Đặt lại mật khẩu tài khoản";

        String description = purpose == OtpPurpose.VERIFY_EMAIL
                ? "Cảm ơn bạn đã tạo tài khoản tại Vaulta. Vui lòng nhập mã xác thực gồm 6 chữ số bên dưới để kích hoạt tài khoản:"
                : "Chúng tôi nhận được yêu cầu đặt lại mật khẩu cho tài khoản Vaulta của bạn. Nhập mã bên dưới để tiếp tục:";

        String safeName = (recipientName == null || recipientName.isBlank()) ? "bạn" : escapeHtml(recipientName);

        String html = """
                <!DOCTYPE html>
                <html lang="vi">
                <head><meta charset="UTF-8"></head>
                <body style="margin:0;padding:0;background:#f4f6f9;font-family:-apple-system,BlinkMacSystemFont,'Segoe UI',Roboto,sans-serif;color:#1e293b;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" style="padding:32px 16px;">
                    <tr>
                      <td align="center">
                        <table role="presentation" width="520" cellspacing="0" cellpadding="0" style="background:#ffffff;border-radius:14px;border:1px solid #e2e8f0;overflow:hidden;">
                          <tr>
                            <td style="background:#0f172a;padding:24px 32px;">
                              <span style="color:#ffffff;font-size:20px;font-weight:700;letter-spacing:-0.3px;">Vaulta</span>
                            </td>
                          </tr>
                          <tr>
                            <td style="padding:32px;">
                              <h2 style="margin:0 0 12px;font-size:20px;color:#0f172a;">%s</h2>
                              <p style="margin:0 0 16px;font-size:15px;line-height:1.6;color:#475569;">Xin chào %s,</p>
                              <p style="margin:0 0 24px;font-size:15px;line-height:1.6;color:#475569;">%s</p>
                              <div style="background:#f8fafc;border:1px dashed #cbd5e1;border-radius:10px;padding:18px;text-align:center;margin-bottom:24px;">
                                <span style="font-size:32px;font-weight:700;letter-spacing:8px;color:#2563eb;font-family:'Courier New',monospace;">%s</span>
                              </div>
                              <p style="margin:0 0 8px;font-size:13px;color:#64748b;">Mã có hiệu lực trong <strong>5 phút</strong> và chỉ sử dụng một lần.</p>
                              <p style="margin:0;font-size:13px;color:#64748b;">Nếu bạn không thực hiện yêu cầu này, vui lòng bỏ qua email này và không chia sẻ mã cho bất kỳ ai.</p>
                            </td>
                          </tr>
                          <tr>
                            <td style="background:#f8fafc;padding:16px 32px;border-top:1px solid #e2e8f0;font-size:12px;color:#94a3b8;">
                              © Vaulta — Hệ thống quản lý tài khoản và bảo mật phiên đăng nhập
                            </td>
                          </tr>
                        </table>
                      </td>
                    </tr>
                  </table>
                </body>
                </html>
                """.formatted(heading, safeName, description, otpCode);

        try {
            MimeMessage message = mailSender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, true, StandardCharsets.UTF_8.name());
            helper.setFrom(new InternetAddress(mailUsername, fromName, StandardCharsets.UTF_8.name()));
            helper.setTo(toEmail);
            helper.setSubject(subject);
            helper.setText(html, true);
            mailSender.send(message);
            log.info("Sent OTP email (purpose={}) to {}", purpose, maskEmail(toEmail));
        } catch (Exception e) {
            log.error("Failed to send OTP email to {}: {}", maskEmail(toEmail), e.getMessage());
            throw new ApiException(
                    HttpStatus.BAD_GATEWAY,
                    "MAIL_SEND_FAILED",
                    "Không thể gửi email xác thực vào lúc này. Vui lòng thử lại sau."
            );
        }
    }

    private String escapeHtml(String text) {
        return text.replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private String maskEmail(String email) {
        int at = email.indexOf('@');
        if (at <= 2) {
            return "***" + (at >= 0 ? email.substring(at) : "");
        }
        return email.substring(0, 2) + "***" + email.substring(at);
    }
}
