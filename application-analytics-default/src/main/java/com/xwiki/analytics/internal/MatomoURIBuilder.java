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

import java.net.URI;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import javax.ws.rs.core.UriBuilder;

/**
 * Builds the URIs of the Matomo API requests.
 * <p>
 * Every parameter value is fully URL-encoded, including the {@code %} character. A value such as a segment
 * ({@code pageUrl==http%3A%2F%2F...}) contains percent-encoded sequences that are meaningful to Matomo, and they
 * must reach Matomo unchanged: if they were left as they are (as {@link UriBuilder#queryParam} does), Matomo would
 * decode them once more and, for instance, an encoded {@code ,} or {@code ;} would become a segment operator.
 *
 * @version $Id$
 * @since 1.4.0
 */
public final class MatomoURIBuilder
{
    private MatomoURIBuilder()
    {
    }

    /**
     * @param address the address of the Matomo server
     * @param parameters the request parameters; parameters with a {@code null} value are ignored
     * @return the URI of the Matomo API request
     */
    public static URI build(String address, Map<String, String> parameters)
    {
        URI base = UriBuilder.fromUri(address).path("index.php").build();
        String query = parameters.entrySet().stream()
            .filter(entry -> Objects.nonNull(entry.getValue()))
            .map(entry -> encode(entry.getKey()) + '=' + encode(entry.getValue()))
            .collect(Collectors.joining("&"));
        return URI.create(base + "?" + query);
    }

    private static String encode(String value)
    {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }
}
