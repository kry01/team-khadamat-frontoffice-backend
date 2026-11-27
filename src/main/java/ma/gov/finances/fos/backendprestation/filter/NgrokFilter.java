//package ma.gov.finances.fos.backendprestation.filter;
//
//import jakarta.servlet.*;
//import jakarta.servlet.http.HttpServletResponse;
//import org.springframework.core.Ordered;
//import org.springframework.core.annotation.Order;
//import org.springframework.stereotype.Component;
//
//import java.io.IOException;
//
//// NgrokFilter.java
//@Component
//@Order(Ordered.HIGHEST_PRECEDENCE+3 )
//public class NgrokFilter implements Filter {
//
//    @Override
//    public void doFilter(ServletRequest req, ServletResponse res, FilterChain chain)
//            throws IOException, ServletException {
//
//        HttpServletResponse httpRes = (HttpServletResponse) res;
//        httpRes.setHeader("ngrok-skip-browser-warning", "true");
//        chain.doFilter(req, res);
//    }
//}