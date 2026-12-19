package ma.ensaj.proptech.dto.response;

import java.time.LocalDateTime;

public record OtpResponse(

    Long challengeId,

    LocalDateTime expiration,

    long resendAfterSeconds

) {}