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
import java.io.InputStream;
import java.net.URI;
import java.util.Locale;
import java.util.Map;
import java.util.MissingResourceException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import javax.inject.Inject;
import javax.inject.Singleton;
import javax.ws.rs.core.UriBuilder;

import org.apache.commons.lang3.StringUtils;
import org.apache.http.HttpEntity;
import org.apache.http.HttpStatus;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.util.EntityUtils;
import org.xwiki.component.annotation.Component;

import com.fasterxml.jackson.databind.node.ObjectNode;
import com.xwiki.analytics.configuration.AnalyticsConfiguration;

/**
 * Provides the vector maps used by the Matomo "Visitor Map" widget, read at runtime from the configured Matomo server
 * plugins/UserCountryMap/svg/<name>.svg
 * <p>
 * The SVG is never forwarded as is: it is parsed and only the outline ({@code d}) and the {@code data-*} attributes of
 * each path are kept, grouped by the id of the enclosing layer ({@code <g id="...">}). This way nothing executable
 * coming from the Matomo server can reach the browser, and the maps don't need to be bundled with the application.
 *
 * @version $Id$
 * @since 1.3.4
 */
@Component(roles = MatomoVisitorMapProvider.class)
@Singleton
public class MatomoVisitorMapProvider
{
    /**
     * Path of the folder holding the maps, relative to the Matomo address.
     */
    public static final String MAPS_PATH = "plugins/UserCountryMap/svg";

    /**
     * Only the world map and the per-country maps (named by their ISO 3166-1 alpha-3 code) can be requested.
     */
    private static final Pattern MAP_NAME = Pattern.compile("^(world|[A-Z]{3})$");

    private static final long MAX_MAP_SIZE = 5L * 1024 * 1024;

    private static final String TOO_BIG = "The map [%s] is too big.";

    // Keep the maps in the cache so we avoid making unnecessary requests. At most a few dozens of MB.
    private final Map<String, ObjectNode> cache = new ConcurrentHashMap<>();

    @Inject
    private AnalyticsConfiguration configuration;

    @Inject
    private HttpClientBuilderFactory httpClientBuilderFactory;

    /**
     * @param name the name of the map: world or an ISO 3166-1 alpha-3 country code.
     * @return true if the name designates a map that can be requested
     */
    public boolean isValidMapName(String name)
    {
        return name != null && MAP_NAME.matcher(name).matches();
    }

    /**
     * Get a map from the Matomo server. Successful responses are cached, per Matomo address.
     *
     * @param name the name of the map: world or an ISO 3166-1 alpha-3 country code
     * @return a JSON object holding the viewBox of the map and its layers.
     */
    public ObjectNode getMap(String name) throws IOException
    {
        if (!isValidMapName(name)) {
            throw new IllegalArgumentException(String.format("Invalid map name [%s].", name));
        }
        String address = this.configuration.getRequestAddress();
        if (StringUtils.isBlank(address)) {
            throw new IOException("The Matomo address is not configured.");
        }
        String cacheKey = address + '|' + name;
        ObjectNode map = this.cache.get(cacheKey);
        if (map == null) {
            map = VisitorMapParser.parse(fetchMap(address, name));
            this.cache.put(cacheKey, map);
        }
        return map;
    }

    /**
     * @param countryCode an ISO 3166-1 alpha-2 country code, as returned by Matomo
     * @return the matching ISO 3166-1 alpha-3 code, or an empty string if the code is unknown.
     */
    public String getCountryISO3Code(String countryCode)
    {
        if (countryCode == null || countryCode.length() != 2) {
            return "";
        }
        try {
            return new Locale("", countryCode.toUpperCase(Locale.ROOT)).getISO3Country();
        } catch (MissingResourceException e) {
            return "";
        }
    }

    private byte[] fetchMap(String address, String name) throws IOException
    {
        URI uri = UriBuilder.fromUri(address).path(MAPS_PATH).path(name + ".svg").build();
        try (CloseableHttpClient client = this.httpClientBuilderFactory.create();
             CloseableHttpResponse response = client.execute(new HttpGet(uri)))
        {
            int status = response.getStatusLine().getStatusCode();
            HttpEntity entity = response.getEntity();
            if (status != HttpStatus.SC_OK || entity == null) {
                EntityUtils.consumeQuietly(entity);
                throw new IOException(String.format("Failed to get the map [%s]: HTTP status [%s].", uri, status));
            }

            if (entity.getContentLength() > MAX_MAP_SIZE) {
                EntityUtils.consumeQuietly(entity);
                throw new IOException(String.format(TOO_BIG, uri));
            }

            try (InputStream content = entity.getContent()) {
                byte[] bytes = content.readNBytes((int) MAX_MAP_SIZE + 1);
                if (bytes.length > MAX_MAP_SIZE) {
                    throw new IOException(String.format(TOO_BIG, uri));
                }
                return bytes;
            }
        }
    }
}
