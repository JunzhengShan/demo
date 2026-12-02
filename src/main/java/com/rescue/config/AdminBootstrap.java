package com.rescue.config;

import com.rescue.dto.Requests;
import com.rescue.service.Accounts;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.env.Environment;

@Configuration
public class AdminBootstrap {
    @Bean
    ApplicationRunner initializeAdministrator(Environment env, Accounts accounts) {
        return args -> {
            String user = env.getProperty("AR_BOOTSTRAP_ADMIN_USERNAME");
            String password = env.getProperty("AR_BOOTSTRAP_ADMIN_PASSWORD");
            if (user == null && password == null) return;
            if (user == null || password == null) throw new IllegalStateException("首次管理员初始化参数不完整");
            accounts.firstAdministrator(new Requests.Register(user,"站点管理员",password));
        };
    }
}

