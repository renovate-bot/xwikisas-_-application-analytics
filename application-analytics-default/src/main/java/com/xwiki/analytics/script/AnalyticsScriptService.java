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
package com.xwiki.analytics.script;

import java.util.List;
import java.util.Map;

import javax.inject.Inject;
import javax.inject.Named;
import javax.inject.Provider;
import javax.inject.Singleton;

import org.apache.commons.lang3.exception.ExceptionUtils;
import org.apache.commons.lang3.tuple.Pair;
import org.slf4j.Logger;
import org.xwiki.component.annotation.Component;
import org.xwiki.script.service.ScriptService;
import org.xwiki.security.authorization.AccessDeniedException;
import org.xwiki.security.authorization.AuthorizationManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.stability.Unstable;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.xpn.xwiki.XWikiContext;
import com.xpn.xwiki.XWikiException;
import com.xwiki.analytics.AnalyticsManager;
import com.xwiki.analytics.configuration.AnalyticsConfiguration;
import com.xwiki.analytics.internal.MatomoVisitorMapProvider;

/**
 * Script service for the Analytics Application.
 *
 * @version $Id$
 * @since 1.0
 */
@Component
@Named("analytics")
@Unstable
@Singleton
public class AnalyticsScriptService implements ScriptService
{
    @Inject
    private AnalyticsConfiguration configuration;

    @Inject
    @Named("Matomo")
    private AnalyticsManager analyticsManager;

    @Inject
    private MatomoVisitorMapProvider visitorMapProvider;

    @Inject
    private Logger logger;

    @Inject
    private AuthorizationManager authorizationManager;

    @Inject
    private Provider<XWikiContext> contextProvider;

    /**
     * Get data from the analytics API, in normalized JSON format.
     *
     * @param parameters a map of the parameters needed for this request
     * @param filters holds the criteria for filtering a dataset.
     * @param jsonNormaliserHint hint specific to the component that will normalize the response, since it's given /
     *     resulted format depends on the context were is used.
     * @return a normalized JSON format
     */
    public JsonNode makeRequest(Map<String, String> parameters, Map<String, String> filters, String jsonNormaliserHint)
        throws AccessDeniedException
    {
        checkAuthorIsAdmin();
        try {
            return analyticsManager.requestData(parameters, filters, jsonNormaliserHint);
        } catch (Exception e) {
            throw new RuntimeException(String.format("Failed to get data for [%s]", jsonNormaliserHint), e);
        }
    }

    /**
     * Endpoint for all the aggregator jobs.
     *
     * @param hint for which aggregator you want to use
     * @throws AccessDeniedException if the author of the calling script is not an administrator of the current wiki
     */
    public void aggregate(String hint) throws AccessDeniedException
    {
        checkAuthorIsAdmin();
        analyticsManager.aggregate(hint);
    }

    /**
     * Endpoint for handling aggregated data for livedata.
     *
     * @param hint for the aggregator used.
     * @param asc if you want the data to be in ascending or descending order
     * @param sortField the field that you want to sort after
     * @param filters map where the keys are the fields and the values are the text that you want to filter after
     * @param pageSize how many elements are on a page
     * @param pageCount current page offset
     * @return a list with jsons
     * @throws JsonProcessingException thrown if the dataSource doesn't store the data in JSON format
     * @throws XWikiException
     * @throws AccessDeniedException if the author of the calling script is not an administrator of the current wiki
     */
    public Pair<Integer, List<JsonNode>> handleData(String hint, String asc, String sortField,
        Map<String, String> filters, int pageSize, int pageCount)
        throws JsonProcessingException, XWikiException, AccessDeniedException
    {
        checkAuthorIsAdmin();
        return analyticsManager.handleData(hint, asc, sortField, filters, pageSize, pageCount);
    }

    /**
     * Get one of the vector maps used by the Matomo "Visitor Map" widget, read from the configured Matomo server. The
     * Matomo server must allow the XWiki server to access the {@code plugins/UserCountryMap/svg/} folder.
     *
     * @param name the name of the map: world or an ISO 3166-1 alpha-3 country code (e.g. DEU)
     * @return a JSON object holding the viewBox of the map and its layers, or null if the map
     *     name is not valid or the map could not be retrieved
     * @since 1.3.4
     */
    public JsonNode getVisitorMap(String name)
    {
        if (!this.visitorMapProvider.isValidMapName(name)) {
            return null;
        }
        try {
            return this.visitorMapProvider.getMap(name);
        } catch (Exception e) {
            this.logger.warn("Failed to get the visitor map [{}]. Root cause is [{}].", name,
                ExceptionUtils.getRootCauseMessage(e));
            return null;
        }
    }

    /**
     * @param countryCode an ISO 3166-1 alpha-2 country code, as returned by Matomo (e.g. de)
     * @return the matching ISO 3166-1 alpha-3 code DEU, or an empty string if the code is unknown
     * @since 1.3.4
     */
    public String getCountryISO3Code(String countryCode)
    {
        return this.visitorMapProvider.getCountryISO3Code(countryCode);
    }

    /**
     * @return true, if the tracking is enabled in the application configuration
     * @since 1.4.0
     */
    public boolean isEnabled()
    {
        return this.configuration.isEnabled();
    }

    /**
     * @return the tracking code that is added to every page.
     * @since 1.4.0
     */
    public String getTrackingCode()
    {
        return this.configuration.getTrackingCode();
    }

    /**
     * @return the address of the Matomo server
     * @since 1.4.0
     */
    public String getRequestAddress()
    {
        return this.configuration.getRequestAddress();
    }

    private void checkAuthorIsAdmin() throws AccessDeniedException
    {
        XWikiContext xcontext = this.contextProvider.get();
        this.authorizationManager.checkAccess(Right.ADMIN, xcontext.getAuthorReference(), xcontext.getWikiReference());
    }
}
