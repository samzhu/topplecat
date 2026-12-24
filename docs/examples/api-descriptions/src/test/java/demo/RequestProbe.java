package demo;

import jakarta.servlet.*;
import jakarta.servlet.http.HttpServletRequest;
import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

/** Test-only, one-field application/x-www-form-urlencoded fixture. Never record cookie values. */
@Component
final class RequestProbe implements Filter {
  record Seen(boolean hasSessionCookie, String usernameLocation) {}

  private final Map<String, Seen> seen = new ConcurrentHashMap<>();

  @Override
  public void doFilter(ServletRequest req, ServletResponse res, FilterChain next)
      throws java.io.IOException, ServletException {
    var r = (HttpServletRequest) req;
    var id = r.getHeader("X-Probe");
    if (id != null && r.getDispatcherType() == DispatcherType.REQUEST) {
      boolean session =
          r.getCookies() != null
              && Arrays.stream(r.getCookies())
                  .anyMatch(cookie -> cookie.getName().equals("JSESSIONID"));
      String location = "ABSENT";
      if (r.getRequestURI().equals("/api/v1/session") && r.getParameter("username") != null) {
        boolean query =
            r.getQueryString() != null
                && Arrays.stream(r.getQueryString().split("&"))
                    .anyMatch(pair -> pair.startsWith("username="));
        boolean form =
            r.getContentLengthLong() > 0
                && r.getContentType() != null
                && r.getContentType().startsWith("application/x-www-form-urlencoded");
        location = query && form ? "AMBIGUOUS" : query ? "QUERY" : form ? "FORM" : "UNKNOWN";
      }
      seen.put(id, new Seen(session, location));
    }
    next.doFilter(req, res);
  }

  Seen take(String id) {
    var observation = seen.remove(id);
    if (observation == null) throw new AssertionError("伺服器沒有觀察到這次請求");
    return observation;
  }
}
