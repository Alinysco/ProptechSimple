package ma.ensaj.proptech;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class ProptechApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProptechApplication.class, args);
    }
}
