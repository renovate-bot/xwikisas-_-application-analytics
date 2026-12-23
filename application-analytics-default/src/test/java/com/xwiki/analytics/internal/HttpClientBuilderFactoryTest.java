/*
 * See the NOTICE file distributed with this work for additional
 * information regarding copyright ownership.
 *
 * This is free software; you can redistribute it and/or modify it
 * under the terms of the GNU Lesser General Public License as
 * published by the Free Software Foundation; either version 2.1 of
 * the License, or (at your option) any later version.
 *
 * This software is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the GNU
 * Lesser General Public License for more details.
 *
 * You should have received a copy of the GNU Lesser General Public
 * License along with this software; if not, write to the Free
 * Software Foundation, Inc., 51 Franklin St, Fifth Floor, Boston, MA
 * 02110-1301 USA, or see the FSF site: http://www.fsf.org.
 */
package com.xwiki.analytics.internal;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CopyOnWriteArrayList;

import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.util.EntityUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Unit tests for {@link HttpClientBuilderFactory}, using a local HTTP server acting as a forward proxy configured
 * through the JVM proxy system properties.
 *
 * @version $Id$
 */
@ComponentTest
class HttpClientBuilderFactoryTest
{
    private static final String TARGET = "http://matomo.invalid/index.php?module=API";

    private static final List<String> PROXY_PROPERTIES = List.of("http.proxyHost", "http.proxyPort",
        "http.nonProxyHosts", "http.proxyUser", "http.proxyPassword");

    @InjectMockComponents
    private HttpClientBuilderFactory factory;

    private HttpServer proxyServer;

    private final Map<String, String> previousProperties = new HashMap<>();

    private final List<String> receivedRequests = new CopyOnWriteArrayList<>();

    private final List<String> receivedAuthorizations = new CopyOnWriteArrayList<>();

    private String expectedAuthorization;

    @BeforeEach
    void setUp() throws IOException
    {
        for (String property : PROXY_PROPERTIES) {
            this.previousProperties.put(property, System.getProperty(property));
            System.clearProperty(property);
        }
        this.proxyServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        this.proxyServer.createContext("/", this::handle);
        this.proxyServer.start();
        System.setProperty("http.proxyHost", "127.0.0.1");
        System.setProperty("http.proxyPort", String.valueOf(this.proxyServer.getAddress().getPort()));
    }

    @AfterEach
    void tearDown()
    {
        this.proxyServer.stop(0);
        this.previousProperties.forEach((property, value) -> {
            if (value == null) {
                System.clearProperty(property);
            } else {
                System.setProperty(property, value);
            }
        });
    }

    private void handle(HttpExchange exchange) throws IOException
    {
        this.receivedRequests.add(exchange.getRequestURI().toString());
        String authorization = exchange.getRequestHeaders().getFirst("Proxy-Authorization");
        this.receivedAuthorizations.add(authorization);
        if (this.expectedAuthorization != null && !this.expectedAuthorization.equals(authorization)) {
            exchange.getResponseHeaders().add("Proxy-Authenticate", "Basic realm=\"proxy\"");
            exchange.sendResponseHeaders(407, -1);
        } else {
            byte[] body = "proxied".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
        }
        exchange.close();
    }

    private String get() throws IOException
    {
        return get(TARGET);
    }

    private String get(String target) throws IOException
    {
        try (CloseableHttpClient client = this.factory.create();
            CloseableHttpResponse response = client.execute(new HttpGet(target))) {
            return EntityUtils.toString(response.getEntity());
        }
    }

    @Test
    void createUsesJVMProxy() throws IOException
    {
        assertEquals("proxied", get());

        assertEquals(List.of(TARGET), this.receivedRequests);
        assertNull(this.receivedAuthorizations.get(0));
    }

    @Test
    void createUsesJVMProxyCredentials() throws IOException
    {
        System.setProperty("http.proxyUser", "alice");
        System.setProperty("http.proxyPassword", "secret");
        this.expectedAuthorization =
            "Basic " + Base64.getEncoder().encodeToString("alice:secret".getBytes(StandardCharsets.UTF_8));

        assertEquals("proxied", get());

        assertEquals(this.expectedAuthorization,
            this.receivedAuthorizations.get(this.receivedAuthorizations.size() - 1));
    }

    @Test
    void createHonorsJVMNonProxyHosts() throws IOException
    {
        // Don't rely on DNS failing for the target host: some networks resolve any name (e.g. wildcard search
        // domains). Use a second local server instead, that is reached directly when the proxy is bypassed.
        HttpServer targetServer = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        targetServer.createContext("/", exchange -> {
            byte[] body = "direct".getBytes(StandardCharsets.UTF_8);
            exchange.sendResponseHeaders(200, body.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(body);
            }
            exchange.close();
        });
        targetServer.start();
        try {
            System.setProperty("http.nonProxyHosts", "127.0.0.1|*.invalid");

            assertEquals("direct", get("http://127.0.0.1:" + targetServer.getAddress().getPort() + "/index.php"));
            assertTrue(this.receivedRequests.isEmpty());
        } finally {
            targetServer.stop(0);
        }
    }
}
