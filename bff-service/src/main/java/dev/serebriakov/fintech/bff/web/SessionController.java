package dev.serebriakov.fintech.bff.web;

import org.springframework.security.core.Authentication;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class SessionController {

    @GetMapping("/api/session")
    public SessionView session(
            Authentication authentication,
            CsrfToken csrfToken
    ) {
        return new SessionView(
                authentication.getName(),
                authentication.getAuthorities().stream()
                        .map(authority -> authority.getAuthority())
                        .sorted()
                        .toList(),
                csrfToken.getHeaderName()
        );
    }

    public record SessionView(
            String subject,
            List<String> authorities,
            String csrfHeader
    ) {
        public SessionView {
            authorities = List.copyOf(authorities);
        }
    }
}
