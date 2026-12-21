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
import java.io.IOException;
import java.util.ArrayDeque;
import java.util.Deque;

import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;

import org.apache.commons.lang3.StringUtils;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;

/**
 * Converts a map of the Matomo "Visitor Map" widget into JSON, keeping only the outline
 * ({@code d}) and the {@code data-*} attributes of each path, grouped by the id.
 *
 * @version $Id$
 * @since 1.3.4
 */
final class VisitorMapParser
{
    private static final String GROUP = "g";

    private static final String OUTLINE = "d";

    private static final String PIXELS = "px";

    private static final String DATA_PREFIX = "data-";

    private static final String VIEW_BOX = "viewBox";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final ObjectNode result = OBJECT_MAPPER.createObjectNode();

    private final ObjectNode layers = this.result.putObject("layers");

    /**
     * The ids of the enclosing groups; an empty string for groups without id.
     */
    private final Deque<String> groups = new ArrayDeque<>();

    private boolean isSvg;

    private VisitorMapParser()
    {
    }

    /**
     * @param svg the content of the SVG file
     * @return a JSON object holding the {@code viewBox} of the map and its {@code layers}
     */
    static ObjectNode parse(byte[] svg) throws IOException
    {
        XMLInputFactory factory = XMLInputFactory.newFactory();
        // The maps declare the SVG DOCTYPE: ignore it and never resolve external entities.
        factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
        factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);

        VisitorMapParser parser = new VisitorMapParser();
        XMLStreamReader reader = null;
        try {
            reader = factory.createXMLStreamReader(new ByteArrayInputStream(svg));
            while (reader.hasNext()) {
                int event = reader.next();
                if (event == XMLStreamConstants.START_ELEMENT) {
                    parser.startElement(reader);
                } else if (event == XMLStreamConstants.END_ELEMENT && GROUP.equals(reader.getLocalName())) {
                    parser.groups.poll();
                }
            }
        } catch (XMLStreamException e) {
            throw new IOException("Failed to parse the map.", e);
        } finally {
            closeQuietly(reader);
        }
        if (!parser.isSvg || parser.layers.isEmpty()) {
            throw new IOException("The response is not a Matomo map.");
        }
        return parser.result;
    }

    private void startElement(XMLStreamReader reader)
    {
        String element = reader.getLocalName();
        if ("svg".equals(element) && !this.isSvg) {
            this.isSvg = true;
            this.result.put(VIEW_BOX, getViewBox(reader));
        } else if (GROUP.equals(element)) {
            this.groups.push(StringUtils.defaultString(reader.getAttributeValue(null, "id")));
        } else if ("path".equals(element)) {
            addPath(reader);
        }
    }

    private String getViewBox(XMLStreamReader reader)
    {
        String viewBox = reader.getAttributeValue(null, VIEW_BOX);
        if (StringUtils.isBlank(viewBox)) {
            String width = StringUtils.removeEnd(reader.getAttributeValue(null, "width"), PIXELS);
            String height = StringUtils.removeEnd(reader.getAttributeValue(null, "height"), PIXELS);
            viewBox = String.format("0 0 %s %s", width, height);
        }
        return viewBox;
    }

    private String getLayer()
    {
        // The layer is given by the closest enclosing group that has an id.
        for (String id : this.groups) {
            if (!id.isEmpty()) {
                return id;
            }
        }
        return "";
    }

    private void addPath(XMLStreamReader reader)
    {
        String layer = getLayer();
        String outline = reader.getAttributeValue(null, OUTLINE);
        if (layer.isEmpty() || StringUtils.isBlank(outline)) {
            return;
        }
        ObjectNode path = OBJECT_MAPPER.createObjectNode();
        path.put(OUTLINE, outline);
        ObjectNode data = path.putObject("data");
        for (int i = 0; i < reader.getAttributeCount(); i++) {
            String attributeName = reader.getAttributeLocalName(i);
            if (attributeName.startsWith(DATA_PREFIX)) {
                data.put(attributeName.substring(DATA_PREFIX.length()), reader.getAttributeValue(i));
            }
        }
        ArrayNode paths =
            this.layers.has(layer) ? (ArrayNode) this.layers.get(layer) : this.layers.putArray(layer);
        paths.add(path);
    }

    private static void closeQuietly(XMLStreamReader reader)
    {
        if (reader != null) {
            try {
                reader.close();
            } catch (XMLStreamException e) {
            }
        }
    }
}
