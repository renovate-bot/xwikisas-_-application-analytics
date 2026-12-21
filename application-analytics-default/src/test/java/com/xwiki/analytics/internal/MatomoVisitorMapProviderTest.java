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

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

import org.apache.http.HttpEntity;
import org.apache.http.StatusLine;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xwiki.analytics.configuration.AnalyticsConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link MatomoVisitorMapProvider}.
 *
 * @version $Id$
 */
@ComponentTest
class MatomoVisitorMapProviderTest
{
    private static final String ADDRESS = "https://matomo.example.org/analytics/";

    @InjectMockComponents
    private MatomoVisitorMapProvider provider;

    @MockComponent
    private AnalyticsConfiguration configuration;

    @MockComponent
    private HttpClientBuilderFactory httpClientBuilderFactory;

    private CloseableHttpClient client;

    private CloseableHttpResponse response;

    private HttpEntity entity;

    private StatusLine statusLine;

    @BeforeEach
    void setUp() throws IOException
    {
        this.client = mock(CloseableHttpClient.class);
        this.response = mock(CloseableHttpResponse.class);
        this.entity = mock(HttpEntity.class);
        this.statusLine = mock(StatusLine.class);
        when(this.configuration.getRequestAddress()).thenReturn(ADDRESS);
        when(this.httpClientBuilderFactory.create()).thenReturn(this.client);
        when(this.client.execute(any())).thenReturn(this.response);
        when(this.response.getStatusLine()).thenReturn(this.statusLine);
        when(this.response.getEntity()).thenReturn(this.entity);
        when(this.statusLine.getStatusCode()).thenReturn(200);
        when(this.entity.getContentLength()).thenReturn(-1L);
    }

    @Test
    void isValidMapName()
    {
        assertTrue(this.provider.isValidMapName("world"));
        assertTrue(this.provider.isValidMapName("DEU"));
        assertFalse(this.provider.isValidMapName(null));
        assertFalse(this.provider.isValidMapName("deu"));
        assertFalse(this.provider.isValidMapName("DE"));
        assertFalse(this.provider.isValidMapName("../../config/config.ini.php"));
        assertFalse(this.provider.isValidMapName("DEU.svg"));
    }

    @Test
    void getMapWithInvalidName() throws IOException
    {
        assertThrows(IllegalArgumentException.class, () -> this.provider.getMap("../index"));
        verify(this.client, never()).execute(any());
    }

    @Test
    void getMapWithoutAddress() throws IOException
    {
        when(this.configuration.getRequestAddress()).thenReturn("");

        IOException exception = assertThrows(IOException.class, () -> this.provider.getMap("DEU"));

        assertEquals("The Matomo address is not configured.", exception.getMessage());
        verify(this.client, never()).execute(any());
    }

    @Test
    void getMap() throws IOException
    {
        mockContent(getResource("country.svg"));

        ObjectNode map = this.provider.getMap("DEU");

        ArgumentCaptor<HttpGet> request = ArgumentCaptor.forClass(HttpGet.class);
        verify(this.client).execute(request.capture());
        assertEquals(ADDRESS + "plugins/UserCountryMap/svg/DEU.svg", request.getValue().getURI().toString());

        assertEquals("0 0 450 451", map.get("viewBox").asText());
        JsonNode layers = map.get("layers");
        assertEquals(2, layers.size());

        JsonNode context = layers.get("context");
        assertEquals(1, context.size());
        assertEquals("M450,335L443,332Z", context.get(0).get("d").asText());
        assertEquals("AUT", context.get(0).get("data").get("iso").asText());

        // Paths nested in a group without id belong to the closest group with an id. Paths without outline and
        // non-data attributes (e.g. event handlers) are dropped.
        JsonNode regions = layers.get("regions");
        assertEquals(2, regions.size());
        JsonNode region = regions.get(0);
        assertEquals("M67,245L72,244Z", region.get("d").asText());
        assertEquals(2, region.size());
        JsonNode data = region.get("data");
        assertEquals(5, data.size());
        assertEquals("GM07", data.get("fips").asText());
        assertEquals("GM06", data.get("fips-").asText());
        assertEquals("DEU", data.get("iso3").asText());
        assertEquals("Nordrhein-Westfalen", data.get("name").asText());
        assertEquals("NW", data.get("p").asText());
        assertEquals("Baden-Württemberg", regions.get(1).get("data").get("name").asText());

        assertFalse(map.toString().contains("alert"));
        assertFalse(map.toString().contains("OUTSIDE_LAYER"));
    }

    @Test
    void getMapIsCached() throws IOException
    {
        mockContent(getResource("country.svg"));

        ObjectNode map = this.provider.getMap("DEU");

        assertSame(map, this.provider.getMap("DEU"));
        verify(this.client, times(1)).execute(any());

        // The cache depends on the Matomo address.
        when(this.configuration.getRequestAddress()).thenReturn("https://other.example.org");
        mockContent(getResource("country.svg"));
        this.provider.getMap("DEU");
        verify(this.client, times(2)).execute(any());
    }

    @Test
    void getMapWithoutViewBox() throws IOException
    {
        mockContent(getResource("noViewBox.svg"));

        assertEquals("0 0 300 200", this.provider.getMap("world").get("viewBox").asText());
    }

    @Test
    void getMapWithoutLayer() throws IOException
    {
        mockContent(getResource("noLayer.svg"));

        IOException exception = assertThrows(IOException.class, () -> this.provider.getMap("world"));

        assertEquals("The response is not a Matomo map.", exception.getMessage());
    }

    @Test
    void getMapWithInvalidXML() throws IOException
    {
        mockContent("<html><body>Not found".getBytes(StandardCharsets.UTF_8));

        IOException exception = assertThrows(IOException.class, () -> this.provider.getMap("world"));

        assertEquals("Failed to parse the map.", exception.getMessage());
    }

    @Test
    void getMapWithErrorStatus() throws IOException
    {
        when(this.statusLine.getStatusCode()).thenReturn(403);

        IOException exception = assertThrows(IOException.class, () -> this.provider.getMap("DEU"));

        assertEquals("Failed to get the map [" + ADDRESS + "plugins/UserCountryMap/svg/DEU.svg]: HTTP status [403].",
            exception.getMessage());

        // Failures are not cached.
        when(this.statusLine.getStatusCode()).thenReturn(200);
        mockContent(getResource("country.svg"));
        this.provider.getMap("DEU");
        verify(this.client, times(2)).execute(any());
    }

    @Test
    void getMapTooBig() throws IOException
    {
        when(this.entity.getContentLength()).thenReturn(10L * 1024 * 1024);

        IOException exception = assertThrows(IOException.class, () -> this.provider.getMap("DEU"));

        assertTrue(exception.getMessage().endsWith("is too big."));
    }

    @Test
    void getMapTooBigWithoutContentLength() throws IOException
    {
        mockContent(new byte[6 * 1024 * 1024]);

        IOException exception = assertThrows(IOException.class, () -> this.provider.getMap("DEU"));

        assertTrue(exception.getMessage().endsWith("is too big."));
    }

    @Test
    void getMapDoesNotResolveExternalEntities(@TempDir File tempDir) throws IOException
    {
        File secret = new File(tempDir, "secret.txt");
        Files.writeString(secret.toPath(), "SECRET_CONTENT");
        String svg = "<?xml version=\"1.0\"?><!DOCTYPE svg [<!ENTITY secret SYSTEM \"" + secret.toURI() + "\">]>"
            + "<svg viewBox=\"0 0 1 1\"><g id=\"countries\"><path d=\"M0,0Z\" data-name=\"&secret;\"/></g></svg>";
        mockContent(svg.getBytes(StandardCharsets.UTF_8));

        try {
            assertFalse(this.provider.getMap("FRA").toString().contains("SECRET_CONTENT"));
        } catch (IOException e) {
            // Failing to parse the map is also fine, as long as the entity is not resolved.
            assertEquals("Failed to parse the map.", e.getMessage());
        }
    }

    @Test
    void getCountryISO3Code()
    {
        assertEquals("DEU", this.provider.getCountryISO3Code("de"));
        assertEquals("ROU", this.provider.getCountryISO3Code("RO"));
        assertEquals("", this.provider.getCountryISO3Code("xx"));
        assertEquals("", this.provider.getCountryISO3Code("deu"));
        assertEquals("", this.provider.getCountryISO3Code(null));
    }

    private void mockContent(byte[] content) throws IOException
    {
        when(this.entity.getContent()).thenReturn(new ByteArrayInputStream(content));
    }

    private byte[] getResource(String name) throws IOException
    {
        try (InputStream stream = getClass().getResourceAsStream("/visitorMap/" + name)) {
            return stream.readAllBytes();
        }
    }
}
