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

import java.util.HashMap;
import java.util.Map;

import javax.inject.Named;
import javax.inject.Provider;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.xwiki.model.reference.DocumentReference;
import org.xwiki.model.reference.WikiReference;
import org.xwiki.security.authorization.AccessDeniedException;
import org.xwiki.security.authorization.AuthorizationManager;
import org.xwiki.security.authorization.Right;
import org.xwiki.test.junit5.mockito.ComponentTest;
import org.xwiki.test.junit5.mockito.InjectMockComponents;
import org.xwiki.test.junit5.mockito.MockComponent;

import com.xpn.xwiki.XWikiContext;
import com.xwiki.analytics.AnalyticsManager;
import com.xwiki.analytics.configuration.AnalyticsConfiguration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link AnalyticsScriptService}.
 *
 * @since 1.4.0
 * @version $Id$
 */
@ComponentTest
class AnalyticsScriptServiceTest
{
    private static final WikiReference WIKI = new WikiReference("xwiki");

    private static final DocumentReference AUTHOR = new DocumentReference("xwiki", "XWiki", "Author");

    @InjectMockComponents
    private AnalyticsScriptService scriptService;

    @MockComponent
    private AnalyticsConfiguration configuration;

    @MockComponent
    @Named("Matomo")
    private AnalyticsManager analyticsManager;

    @MockComponent
    private AuthorizationManager authorizationManager;

    @MockComponent
    private Provider<XWikiContext> contextProvider;

    @BeforeEach
    void setUp()
    {
        XWikiContext xcontext = mock(XWikiContext.class);
        when(this.contextProvider.get()).thenReturn(xcontext);
        when(xcontext.getAuthorReference()).thenReturn(AUTHOR);
        when(xcontext.getWikiReference()).thenReturn(WIKI);
    }

    private void denyAuthor() throws AccessDeniedException
    {
        doThrow(new AccessDeniedException(Right.ADMIN, AUTHOR, WIKI)).when(this.authorizationManager)
            .checkAccess(Right.ADMIN, AUTHOR, WIKI);
    }

    @Test
    void makeRequestWhenAuthorIsAdmin() throws Exception
    {
        Map<String, String> parameters = new HashMap<>();
        this.scriptService.makeRequest(parameters, null, "hint");

        verify(this.authorizationManager).checkAccess(Right.ADMIN, AUTHOR, WIKI);
        verify(this.analyticsManager).requestData(parameters, null, "hint");
    }

    @Test
    void makeRequestWhenAuthorIsNotAdmin() throws Exception
    {
        denyAuthor();

        assertThrows(AccessDeniedException.class, () -> this.scriptService.makeRequest(new HashMap<>(), null, "h"));
        verify(this.analyticsManager, never()).requestData(anyMap(), any(), anyString());
    }

    @Test
    void makeRequestWrapsErrors() throws Exception
    {
        when(this.analyticsManager.requestData(anyMap(), any(), anyString())).thenThrow(new RuntimeException("x"));

        RuntimeException exception =
            assertThrows(RuntimeException.class, () -> this.scriptService.makeRequest(new HashMap<>(), null, "h"));
        assertEquals("Failed to get data for [h]", exception.getMessage());
    }

    @Test
    void aggregateWhenAuthorIsNotAdmin() throws Exception
    {
        denyAuthor();

        assertThrows(AccessDeniedException.class, () -> this.scriptService.aggregate("last_visit"));
        verify(this.analyticsManager, never()).aggregate(anyString());
    }

    @Test
    void aggregateWhenAuthorIsAdmin() throws Exception
    {
        this.scriptService.aggregate("last_visit");

        verify(this.analyticsManager).aggregate("last_visit");
    }

    @Test
    void handleDataWhenAuthorIsNotAdmin() throws Exception
    {
        denyAuthor();

        assertThrows(AccessDeniedException.class,
            () -> this.scriptService.handleData("last_visit", "asc", "", new HashMap<>(), 10, 0));
        verify(this.analyticsManager, never()).handleData(anyString(), anyString(), anyString(), anyMap(), anyInt(),
            anyInt());
    }

    @Test
    void handleDataWhenAuthorIsAdmin() throws Exception
    {
        Map<String, String> filters = new HashMap<>();
        this.scriptService.handleData("last_visit", "asc", "label", filters, 10, 0);

        verify(this.analyticsManager).handleData("last_visit", "asc", "label", filters, 10, 0);
    }

    @Test
    void publicConfigurationValuesNeedNoRights()
    {
        when(this.configuration.isEnabled()).thenReturn(true);
        when(this.configuration.getTrackingCode()).thenReturn("<script></script>");
        when(this.configuration.getRequestAddress()).thenReturn("https://matomo/");

        assertTrue(this.scriptService.isEnabled());
        assertEquals("<script></script>", this.scriptService.getTrackingCode());
        assertEquals("https://matomo/", this.scriptService.getRequestAddress());
        verify(this.configuration, never()).getAuthenticationToken();
    }
}
