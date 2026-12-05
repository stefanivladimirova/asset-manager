package bg.assetmanager.security.filter;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.*;

class XssRequestWrapperTest {

    @Test
    void scriptTagStripped() {
        String input    = "<script>alert('xss')</script>hello";
        String expected = "hello";
        assertThat(XssRequestWrapper.sanitize(input)).isEqualTo(expected);
    }

    @Test
    void inlineEventHandlerStripped() {
        String input = "<img src=x onerror=alert(1)>";
        // HTML tags removed, event handler removed
        assertThat(XssRequestWrapper.sanitize(input)).doesNotContain("onerror");
    }

    @Test
    void javascriptProtocolStripped() {
        String input = "javascript:alert('xss')";
        assertThat(XssRequestWrapper.sanitize(input)).doesNotContain("javascript:");
    }

    @Test
    void htmlTagsRemoved() {
        String input = "<b>bold</b> text";
        assertThat(XssRequestWrapper.sanitize(input))
            .doesNotContain("<b>")
            .contains("bold")
            .contains("text");
    }

    @Test
    void safeValueUnchanged() {
        String input = "INV-2024-001";
        assertThat(XssRequestWrapper.sanitize(input)).isEqualTo("INV-2024-001");
    }

    @Test
    void nullValueReturnsNull() {
        assertThat(XssRequestWrapper.sanitize(null)).isNull();
    }

    @Test
    void mixedAttackVector() {
        String input = "<script>document.cookie</script><b onclick=steal()>click</b>";
        String result = XssRequestWrapper.sanitize(input);
        assertThat(result).doesNotContain("<script>").doesNotContain("onclick");
    }
}
