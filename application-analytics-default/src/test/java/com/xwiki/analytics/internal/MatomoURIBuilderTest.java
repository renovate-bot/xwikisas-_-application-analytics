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
import java.util.LinkedHashMap;
import java.util.Map;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Unit tests for {@link MatomoURIBuilder}.
 *
 * @version $Id$
 */
class MatomoURIBuilderTest
{
    @Test
    void build()
    {
        Map<String, String> parameters = new LinkedHashMap<>();
        parameters.put("method", "Live.getLastVisitsDetails");
        // An encoded ',' inside a segment value must not become a segment operator once decoded by Matomo.
        parameters.put("segment", "pageUrl==x%2CvisitCount%3E%3D1");
        parameters.put("date", "2026-01-01,2026-12-31");
        parameters.put("braces", "{x}");
        parameters.put("ignored", null);

        URI uri = MatomoURIBuilder.build("https://matomo.example/", parameters);

        assertEquals("https://matomo.example/index.php?method=Live.getLastVisitsDetails"
            + "&segment=pageUrl%3D%3Dx%252CvisitCount%253E%253D1&date=2026-01-01%2C2026-12-31&braces=%7Bx%7D",
            uri.toString());
        assertEquals("pageUrl==x%2CvisitCount%3E%3D1&date=2026-01-01,2026-12-31&braces={x}",
            uri.getQuery().substring(uri.getQuery().indexOf("pageUrl")));
    }
}
