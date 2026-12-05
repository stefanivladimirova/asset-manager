package bg.assetmanager.security.filter;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletRequestWrapper;

import java.util.regex.Pattern;

/**
 * МП — XSS защита: strip потенциално опасни символи/тагове от
 * query параметри и headers.
 *
 * Прилага се само на String стойности — JSON body не се докосва
 * (Jackson десериализира директно в Java обекти с @Valid).
 */
public class XssRequestWrapper extends HttpServletRequestWrapper {

    // Премахва <script>, event handlers (on*=), javascript: URI и HTML тагове
    private static final Pattern SCRIPT_TAG   = Pattern.compile(
        "<script[^>]*>.*?</script>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern ON_HANDLER   = Pattern.compile(
        "\\bon\\w+\\s*=", Pattern.CASE_INSENSITIVE);
    private static final Pattern JS_PROTO     = Pattern.compile(
        "javascript\\s*:", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_TAG     = Pattern.compile(
        "<[^>]+>", Pattern.CASE_INSENSITIVE);

    public XssRequestWrapper(HttpServletRequest request) {
        super(request);
    }

    @Override
    public String getParameter(String name) {
        return sanitize(super.getParameter(name));
    }

    @Override
    public String[] getParameterValues(String name) {
        String[] values = super.getParameterValues(name);
        if (values == null) return null;
        String[] sanitized = new String[values.length];
        for (int i = 0; i < values.length; i++) {
            sanitized[i] = sanitize(values[i]);
        }
        return sanitized;
    }

    @Override
    public String getHeader(String name) {
        return sanitize(super.getHeader(name));
    }

    public static String sanitize(String value) {
        if (value == null) return null;
        String result = value;
        result = SCRIPT_TAG.matcher(result).replaceAll("");
        result = ON_HANDLER.matcher(result).replaceAll("");
        result = JS_PROTO.matcher(result).replaceAll("");
        result = HTML_TAG.matcher(result).replaceAll("");
        return result.trim();
    }
}
