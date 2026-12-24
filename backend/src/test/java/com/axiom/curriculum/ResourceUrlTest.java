package com.axiom.curriculum;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ResourceUrlTest {

    @ParameterizedTest
    @ValueSource(strings = {"https://example.com", "http://localhost:8080/a", "HTTPS://Example.com/a?b=c|d#e",
            "https://pt.wikipedia.org/wiki/Programação", "https://ação.com.br/", "https://example.com?q=1",
            "https://medium.com/@someone/post", "http://192.168.0.1", "http://[::1]:3000/"})
    void accepts(String url) {
        assertThat(ResourceUrl.isValid(url)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"example.com", "www.example.com/a", "ftp://example.com", "javascript:alert(1)",
            "javascript://example.com/%0aalert(1)", "data:text/html,x", "mailto:a@example.com", "/topics/x",
            "//example.com", "https:", "https://", "https:///a", "https:example.com", "https://?q=1", "https://:80",
            "https://exa mple.com", "https://example.com/a b", "https://example.com/a\nb", "https://example.com\\a",
            "https://known.com@example.com", "https://example.com:port", "https://example.com:99999",
            "https://.example.com", "https://example..com", "see https://example.com", "https://example.com/\"<b>"})
    void rejects(String url) {
        assertThat(ResourceUrl.isValid(url)).isFalse();
    }

    @Test
    void rejectsWhatIsTooLong() {
        String url = "https://example.com/";
        assertThat(ResourceUrl.isValid(url + "a".repeat(ResourceUrl.MAX_LENGTH - url.length()))).isTrue();
        assertThat(ResourceUrl.isValid(url + "a".repeat(ResourceUrl.MAX_LENGTH - url.length() + 1))).isFalse();
    }
}
