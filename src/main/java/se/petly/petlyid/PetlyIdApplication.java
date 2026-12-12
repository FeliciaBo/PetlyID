package se.petly.petlyid;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling // for the data clean-up in privacy/RetentionJobs
public class PetlyIdApplication {

    public static void main(String[] args) {
        SpringApplication.run(PetlyIdApplication.class, args);
    }
}
