package com.example.miniloadbalancer;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class MiniLoadBalancerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MiniLoadBalancerApplication.class, args);
    }
}
