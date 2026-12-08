package com.outbroker;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class OutbrokerApplication {

    public static void main(String[] args) {
        SpringApplication.run(OutbrokerApplication.class, args);
    }
}
