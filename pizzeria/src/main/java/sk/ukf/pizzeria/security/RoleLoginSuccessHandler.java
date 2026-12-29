package sk.ukf.pizzeria.security;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Optional;
import org.springframework.security.core.Authentication;
import org.springframework.security.web.authentication.SavedRequestAwareAuthenticationSuccessHandler;
import org.springframework.security.web.savedrequest.HttpSessionRequestCache;
import org.springframework.security.web.savedrequest.RequestCache;

/** Employees always start on their own page. Others continue to the page they wanted, or to the home page. */
public class RoleLoginSuccessHandler extends SavedRequestAwareAuthenticationSuccessHandler {
    private final RequestCache savedRequests = new HttpSessionRequestCache();

    public RoleLoginSuccessHandler() {
        setRequestCache(savedRequests);
    }

    @Override
    public void onAuthenticationSuccess(HttpServletRequest request, HttpServletResponse response,
                                        Authentication authentication) throws ServletException, IOException {
        Optional<String> staffHome = StaffHome.of(authentication);
        if (staffHome.isEmpty()) {
            super.onAuthenticationSuccess(request, response, authentication);
            return;
        }
        savedRequests.removeRequest(request, response);
        clearAuthenticationAttributes(request);
        getRedirectStrategy().sendRedirect(request, response, staffHome.get());
    }
}
