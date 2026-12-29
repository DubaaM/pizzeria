package sk.ukf.pizzeria.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import jakarta.servlet.DispatcherType;
import sk.ukf.pizzeria.security.BcryptPasswordEncoder;
import sk.ukf.pizzeria.security.RoleLoginSuccessHandler;

@Configuration
@EnableMethodSecurity
public class SecurityConfig {
    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        return http
            .authorizeHttpRequests(authorize -> authorize
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/", "/menu", "/about", "/contact", "/pizza/**", "/register", "/login",
                    "/css/**", "/js/**", "/images/**", "/models/**").permitAll()
                .requestMatchers("/cart/**", "/orders/**").hasRole("CUSTOMER")
                .requestMatchers("/cook/**").hasRole("COOK")
                .requestMatchers("/courier/**").hasRole("COURIER")
                .anyRequest().authenticated())
            .formLogin(login -> login.loginPage("/login")
                .usernameParameter("email")
                .successHandler(new RoleLoginSuccessHandler())
                .permitAll())
            .logout(logout -> logout.logoutUrl("/logout").logoutSuccessUrl("/login?logout"))
            .build();
    }

    @Bean
    PasswordEncoder passwordEncoder() {
        return new BcryptPasswordEncoder();
    }
}
