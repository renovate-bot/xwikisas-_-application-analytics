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

import java.nio.charset.StandardCharsets;
import java.util.List;

import org.apache.http.HttpEntity;
import org.apache.http.client.entity.UrlEncodedFormEntity;
import org.apache.http.message.BasicNameValuePair;

/**
 * Helpers for the requests sent to the Matomo API.
 *
 * @version $Id$
 * @since 1.4.0
 */
public final class MatomoRequests
{
    /**
     * The name of the Matomo request parameter holding the authentication token.
     */
    public static final String TOKEN_AUTH = "token_auth";

    private MatomoRequests()
    {
    }

    /**
     * Create the body of a Matomo API request holding the authentication token.
     *
     * @param token the authentication token
     * @return the request body
     */
    public static HttpEntity createTokenEntity(String token)
    {
        return new UrlEncodedFormEntity(List.of(new BasicNameValuePair(TOKEN_AUTH, token)), StandardCharsets.UTF_8);
    }
}
