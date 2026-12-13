package com.gurukul.authservice.password;

import com.gurukul.authservice.dto.UserDto;
import com.gurukul.authservice.mail.EmailService;
import com.gurukul.authservice.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
@RequiredArgsConstructor
@Transactional
public class PasswordResetService {

    private static final Duration TOKEN_TTL = Duration.ofMinutes(15);

    private final PasswordResetTokenRepository tokenRepository;
    private final UserService userService;
    private final EmailService emailService;

    @Value("${app.public-base-url:http://localhost:3000}")
    private String publicBaseUrl;

    public void requestReset(String emailOrUsername) {
        Optional<UserDto> userOpt = userService.findOptionalByEmailOrUsername(emailOrUsername);
        if (userOpt.isEmpty()) {
            // Do not leak whether the account exists
            return;
        }

        UserDto user = userOpt.get();
        String token = UUID.randomUUID().toString();
        tokenRepository.save(PasswordResetToken.builder()
                .token(token)
                .userId(user.userId())
                .email(user.email())
                .expiresAt(Instant.now().plus(TOKEN_TTL))
                .used(false)
                .build());

        String resetUrl = publicBaseUrl + "/reset-password?token=" + token;
        emailService.sendEmail(
                user.email(),
                "Gurukul Tutor - Password Reset Request",
                "Hello " + user.username() + ",\n\n"
                        + "A password reset was requested for your Gurukul Tutor account.\n"
                        + "Click the link below (valid for 15 minutes) to set a new password:\n"
                        + resetUrl + "\n\n"
                        + "Or enter this reset token: " + token + "\n\n"
                        + "If you did not request this, you can safely ignore this email."
        );
    }

    public void confirmReset(String token, String newPassword) {
        if (token == null || token.isBlank() || newPassword == null || newPassword.length() < 6) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Valid reset token and password (min 6 characters) are required");
        }

        PasswordResetToken resetToken = tokenRepository.findByToken(token.trim())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid reset token"));

        if (resetToken.isUsed() || resetToken.getExpiresAt().isBefore(Instant.now())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reset token has expired or already been used");
        }

        userService.resetPassword(resetToken.getUserId(), newPassword);
        resetToken.setUsed(true);
        tokenRepository.save(resetToken);
    }
}
