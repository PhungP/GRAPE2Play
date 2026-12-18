package com.grape.play.wiim.api;

import java.io.IOException;

/** Seam for the network. Phase 2 provides an OkHttp implementation (scoped TLS trust); tests use a scripted fake. */
public interface WiiMHttpTransport {
    /** Performs GET of "/httpapi.asp?command=..." (as built by [WiiMEndpointResolver]) and returns the body text. Throws IOException on any transport failure. */
    String get(String pathAndQuery) throws IOException;
}
