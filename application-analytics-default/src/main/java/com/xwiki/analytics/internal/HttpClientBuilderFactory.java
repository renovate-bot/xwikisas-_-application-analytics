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

import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClients;
import org.xwiki.component.annotation.Component;
import org.xwiki.stability.Unstable;

import javax.inject.Singleton;

/**
 * Factory for creating the HttpClient used to communicate with Matomo.
 *
 * @version  $Id$
 * @since 1.0
 */
@Component(roles = HttpClientBuilderFactory.class)
@Singleton
@Unstable
public class HttpClientBuilderFactory
{
    /**
     * Creates a HttpClient that uses the JVM system properties, like the rest of XWiki. In particular, the requests
     * go through the proxy configured with the standard {@code http.proxyHost}, {@code http.proxyPort},
     * {@code https.proxyHost}, {@code https.proxyPort} and {@code http.nonProxyHosts} properties (and
     * {@code http.proxyUser}, {@code http.proxyPassword}, {@code https.proxyUser}, {@code https.proxyPassword} when
     * the proxy requires authentication).
     *
     * @return a new HttpClient
     */
    public CloseableHttpClient create()
    {
        return HttpClients.createSystem();
    }
}
