package ma.ensaj.proptech.service;

import lombok.RequiredArgsConstructor;

import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;

    public void sendOtp(String email, String code) {

        SimpleMailMessage message =
                new SimpleMailMessage();

        message.setFrom("noreply@proptech.local");

        message.setTo(email);

        message.setSubject(
            "PropTech - Confirmation du contrat"
        );

        message.setText(
            "Votre code de confirmation est : "
            + code
            + "\nCe code expire dans 5 minutes."
        );

        mailSender.send(message);
    }
}