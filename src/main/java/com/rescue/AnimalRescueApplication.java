package com.rescue;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration;

@SpringBootApplication(exclude = UserDetailsServiceAutoConfiguration.class)
@MapperScan("com.rescue.mapper")
public class AnimalRescueApplication {
    public static void main(String[] args) {
        SpringApplication.run(AnimalRescueApplication.class, args);
    }
}

