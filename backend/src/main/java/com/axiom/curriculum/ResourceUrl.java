package com.axiom.curriculum;

import java.net.IDN;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Which addresses a Learning Resource may have. The UI turns them into links, so only http and https are accepted. */
final class ResourceUrl {

    static final int MAX_LENGTH = 2000;

    /** The path and the query are not checked further: real links have characters that {@link URI} refuses. */
    private static final Pattern FORMAT =
            Pattern.compile("https?://([^/?#]+)([/?#].*)?", Pattern.CASE_INSENSITIVE);
    private static final Pattern FORBIDDEN = Pattern.compile("[\\p{Cntrl}\\s\\p{Z}\\\\<>\"]");

    private ResourceUrl() {
    }

    static boolean isValid(String url) {
        Matcher matcher = FORMAT.matcher(url);
        return url.length() <= MAX_LENGTH && !FORBIDDEN.matcher(url).find() && matcher.matches()
                && isHost(matcher.group(1));
    }

    /** A host with an optional port. No user name: {@code https://known.com@other.com} leads to other.com. */
    private static boolean isHost(String authority) {
        try {
            URI uri = new URI("http://" + IDN.toASCII(authority));
            return uri.getHost() != null && uri.getUserInfo() == null && uri.getPort() <= 65535;
        } catch (URISyntaxException | IllegalArgumentException e) {
            return false;
        }
    }
}
